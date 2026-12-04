package use_case.view_nutrition;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import entity.Ingredient;
import entity.Recipe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.ViewNutritionOutputData.DataStatus;
import use_case.view_nutrition.ViewNutritionOutputData.IngredientBreakdown;
import use_case.view_nutrition.ViewNutritionOutputData.NutritionValues;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewNutritionInteractorTest {

    private static final double TOLERANCE = 0.000_001;
    private static final Duration LOOKUP_TIMEOUT = Duration.ofSeconds(5);
    private static final String IMPORTED_RECIPE_ID = "imported-recipe";
    private static final ServingResolver SERVING_RESOLVER =
            new ServingResolver(IMPORTED_RECIPE_ID::equals);

    @Test
    void testCalculateTotalNutrition() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(100.0, 10.0, 20.0, 5.0));
        Recipe recipe = recipe(List.of(ingredient("rice", 200.0, "g")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNutrition(output.getTotalNutrition(), 200.0, 20.0, 40.0, 10.0);
        assertTrue(output.isTotalComplete());
        assertEquals(DataStatus.AVAILABLE,
                output.getIngredientBreakdown().get(0).getStatus());
    }

    @Test
    void testCalculateNutritionPerServing() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("pasta", nutrition(100.0, 8.0, 20.0, 4.0));
        Recipe recipe = recipe(List.of(ingredient("pasta", 800.0, "g")), 4);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNutrition(output.getTotalNutrition(), 800.0, 64.0, 160.0, 32.0);
        assertNutrition(output.getPerServingNutrition(), 200.0, 16.0, 40.0, 8.0);
        assertTrue(output.isPerServingAvailable());
        assertEquals(ServingProvenance.GIVEN, output.getServingProvenance());
    }

    @Test
    void testExtractsUnambiguousServingCountFromInstructions() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("pasta", nutrition(600.0, 30.0, 90.0, 18.0));
        Recipe recipe = recipeWithInstructions(
                List.of(ingredient("pasta", 100.0, "g")), null,
                List.of("Cook the pasta for 12 minutes.", "Makes 6 servings."));

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertEquals(6, output.getServings());
        assertEquals(ServingProvenance.ESTIMATED, output.getServingProvenance());
        assertNutrition(output.getPerServingNutrition(), 100.0, 5.0, 15.0, 3.0);
        assertTrue(output.getNotes().contains(
                "Serving count was estimated from an explicit recipe instruction."));
    }

    @Test
    void testRecognizesSupportedServingInstructionPhrases() {
        for (String instruction : List.of(
                "Serves 4.", "Yield: 4 portions", "Makes 4 servings")) {
            FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
            dataAccess.addNutrition("rice", nutrition(400.0, 20.0, 80.0, 8.0));
            Recipe recipe = recipeWithInstructions(
                    List.of(ingredient("rice", 100.0, "g")), null,
                    List.of(instruction));

            ViewNutritionOutputData output = execute(recipe, dataAccess);

            assertEquals(4, output.getServings(), instruction);
            assertEquals(ServingProvenance.ESTIMATED,
                    output.getServingProvenance(), instruction);
        }
    }

    @Test
    void testGivenServingCountTakesPriorityOverInstructions() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(400.0, 20.0, 80.0, 8.0));
        Recipe recipe = recipeWithInstructions(
                List.of(ingredient("rice", 100.0, "g")), 2,
                List.of("Makes 6 servings."));

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertEquals(2, output.getServings());
        assertEquals(ServingProvenance.GIVEN, output.getServingProvenance());
        assertEquals(200.0,
                output.getPerServingNutrition().getCaloriesKcal(), TOLERANCE);
    }

    @Test
    void testUnrelatedNumbersRangesAndRawWeightDoNotInventServings() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("water", nutrition(0.0, 0.0, 0.0, 0.0));
        dataAccess.addNutrition("oil", nutrition(900.0, 0.0, 0.0, 100.0));
        Recipe recipe = recipeWithInstructions(List.of(
                ingredient("water", 1000.0, "g"),
                ingredient("oil", 100.0, "g"),
                ingredient("salt", null, "to taste")
        ), null, List.of(
                "Heat at 350 degrees for 20 minutes.",
                "Serves 4 to 6 depending on portion size."));

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNull(output.getServings());
        assertEquals(ServingProvenance.UNKNOWN, output.getServingProvenance());
        assertFalse(output.isPerServingAvailable());
        assertUnavailable(output.getPerServingNutrition());
    }

    @Test
    void testAmbiguousServingCountsAndNonServingYieldRemainUnknown() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(400.0, 20.0, 80.0, 8.0));
        Recipe recipe = recipeWithInstructions(
                List.of(ingredient("rice", 100.0, "g")), null,
                List.of("Serves 4 for lunch.",
                        "Makes 6 portions for a tasting menu.",
                        "Yield: 12 cookies."));

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNull(output.getServings());
        assertEquals(ServingProvenance.UNKNOWN, output.getServingProvenance());
        assertFalse(output.isPerServingAvailable());
    }

    @Test
    void testConvertSupportedWeightUnits() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("grams", nutrition(100.0, 10.0, 20.0, 5.0));
        dataAccess.addNutrition("kilograms", nutrition(100.0, 10.0, 20.0, 5.0));
        dataAccess.addNutrition("milligrams", nutrition(100.0, 10.0, 20.0, 5.0));
        Recipe recipe = recipe(List.of(
                ingredient("grams", 200.0, "g"),
                ingredient("kilograms", 0.2, "kg"),
                ingredient("milligrams", 200_000.0, "mg")
        ), 1);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNutrition(output.getTotalNutrition(), 600.0, 60.0, 120.0, 30.0);
        for (IngredientBreakdown breakdown : output.getIngredientBreakdown()) {
            assertEquals(200.0,
                    breakdown.getContribution().getCaloriesKcal(), TOLERANCE);
            assertFalse(breakdown.isEstimatedWeight());
        }
    }

    @Test
    void testConvertSupportedImperialWeightUnits() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        List<String> units = List.of(
                "lb", "lbs", "pound", "pounds",
                "oz", "ounce", "ounces");
        List<Ingredient> ingredients = new java.util.ArrayList<>();
        for (int index = 0; index < units.size(); index++) {
            final String name = "mass-" + index;
            dataAccess.addNutrition(name,
                    nutrition(100.0, 10.0, 20.0, 5.0));
            ingredients.add(ingredient(name, 1.0, units.get(index)));
        }

        ViewNutritionOutputData output = execute(
                recipe(ingredients, 1), dataAccess);

        final double expectedPounds = 453.59237;
        final double expectedOunces = 28.349523125;
        for (int index = 0; index < output.getIngredientBreakdown().size(); index++) {
            final IngredientBreakdown row = output.getIngredientBreakdown().get(index);
            final boolean pounds = index < 4;
            assertEquals(pounds ? "lb" : "oz", row.getUnit());
            assertEquals(pounds ? expectedPounds : expectedOunces,
                    row.getContribution().getCaloriesKcal(), TOLERANCE);
            assertEquals(DataStatus.AVAILABLE, row.getStatus());
            assertFalse(row.isEstimatedWeight());
        }
    }

    @Test
    void testImperialMassDescriptionDoesNotChangeFoodIdentity() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Chicken",
                nutrition(100.0, 10.0, 20.0, 5.0));
        Ingredient ingredient = ingredient(
                "Chicken", 1.0, "pounds Boneless skin");

        ViewNutritionOutputData output = execute(
                recipe(List.of(ingredient), 1), dataAccess);
        IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertEquals(453.59237,
                row.getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals("lb", row.getUnit());
        assertEquals("Chicken", ingredient.getName());
        assertEquals("pounds Boneless skin", ingredient.getUnit());
        assertFalse(row.isEstimatedWeight());
    }

    @Test
    void testEquivalentIngredientNamesShareOneLookupAndKeepRowOrder() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Rice",
                nutrition(100.0, 10.0, 20.0, 5.0));
        Recipe recipe = recipe(List.of(
                ingredient("Rice", 100.0, "g"),
                ingredient("RICE", 200.0, "g")), 1);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertEquals(1, dataAccess.findCalls.get());
        assertEquals("Rice", output.getIngredientBreakdown().get(0).getIngredientName());
        assertEquals("RICE", output.getIngredientBreakdown().get(1).getIngredientName());
        assertEquals(100.0, output.getIngredientBreakdown().get(0)
                .getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals(200.0, output.getIngredientBreakdown().get(1)
                .getContribution().getCaloriesKcal(), TOLERANCE);
    }

    @Test
    void testEquivalentIngredientsRequestPortionsWhenAnyRowNeedsThem() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Tomato", new IngredientNutritionData(
                20.0, 1.0, 4.0, 0.2, false, null, Map.of("pc", 50.0)));
        Recipe recipe = recipe(List.of(
                ingredient("Tomato", 100.0, "g"),
                ingredient("Tomato", 2.0, "unspecified")), 1);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertEquals(1, dataAccess.findCalls.get());
        assertEquals(1, dataAccess.portionFindCalls.get());
        assertEquals(DataStatus.AVAILABLE,
                output.getIngredientBreakdown().get(0).getStatus());
        assertEquals(DataStatus.ESTIMATED,
                output.getIngredientBreakdown().get(1).getStatus());
    }

    @Test
    void testNutritionLookupsUseAtMostThreeConcurrentRequests() throws Exception {
        BlockingNutritionDataAccess dataAccess = new BlockingNutritionDataAccess();
        List<Ingredient> ingredients = List.of(
                ingredient("one", 100.0, "g"),
                ingredient("two", 100.0, "g"),
                ingredient("three", 100.0, "g"),
                ingredient("four", 100.0, "g"),
                ingredient("five", 100.0, "g"),
                ingredient("six", 100.0, "g"));
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ExecutorService lookupExecutor = Executors.newFixedThreadPool(3);
        ViewNutritionInteractor interactor = createInteractor(
                dataAccess, outputBoundary, lookupExecutor, LOOKUP_TIMEOUT);
        ExecutorService caller = Executors.newSingleThreadExecutor();

        try {
            Future<?> calculation = caller.submit(() -> interactor.execute(
                    new ViewNutritionInputData(74L, recipe(ingredients, 1))));
            assertTrue(dataAccess.firstBatchStarted.await(2, TimeUnit.SECONDS));
            dataAccess.releaseRequests.countDown();
            calculation.get(3, TimeUnit.SECONDS);

            assertEquals(3, dataAccess.maximumConcurrent.get());
            assertNotNull(outputBoundary.outputData);
            for (int index = 0; index < ingredients.size(); index++) {
                assertEquals(ingredients.get(index).getName(),
                        outputBoundary.outputData.getIngredientBreakdown()
                                .get(index).getIngredientName());
            }
        }
        finally {
            dataAccess.releaseRequests.countDown();
            caller.shutdownNow();
            lookupExecutor.shutdownNow();
        }
    }

    @Test
    void testInjectedExecutorCompletesInReverseOrderWithOneMissingIngredient() throws Exception {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(100.0, 10.0, 20.0, 5.0));
        LinkedBlockingQueue<Runnable> queued = new LinkedBlockingQueue<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                dataAccess, outputBoundary, queued::add, LOOKUP_TIMEOUT);
        Recipe recipe = recipe(List.of(ingredient("rice", 100.0, "g"),
                ingredient("missing", 100.0, "g")), 1);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<?> request = caller.submit(() -> interactor.execute(
                    new ViewNutritionInputData(76L, recipe)));
            Runnable riceLookup = takeLookup(queued);
            takeLookup(queued).run();
            riceLookup.run();
            request.get(5, TimeUnit.SECONDS);

            assertNull(outputBoundary.errorMessage);
            List<IngredientBreakdown> rows = outputBoundary.outputData.getIngredientBreakdown();
            assertEquals("rice", rows.get(0).getIngredientName());
            assertEquals(DataStatus.AVAILABLE, rows.get(0).getStatus());
            assertEquals("missing", rows.get(1).getIngredientName());
            assertEquals(DataStatus.NOT_AVAILABLE, rows.get(1).getStatus());
            assertFalse(outputBoundary.outputData.isTotalComplete());
        }
        finally {
            caller.shutdownNow();
        }
    }

    @Test
    void testLookupFailurePreservesAHealthySiblingThatFinishesLater() throws Exception {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess() {
            @Override
            public Optional<IngredientNutritionData> findNutrition(String name) {
                if ("broken".equals(name)) {
                    throw new IllegalStateException("Nutrition service unavailable");
                }
                return super.findNutrition(name);
            }
        };
        dataAccess.addNutrition("waiting", nutrition(100.0, 10.0, 20.0, 5.0));
        LinkedBlockingQueue<Runnable> queued = new LinkedBlockingQueue<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                dataAccess, outputBoundary, queued::add, LOOKUP_TIMEOUT);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<?> request = caller.submit(() -> interactor.execute(new ViewNutritionInputData(
                    82L, recipe(List.of(ingredient("waiting", 100.0, "g"),
                    ingredient("broken", 100.0, "g")), 1))));
            Runnable unfinished = takeLookup(queued);
            takeLookup(queued).run();
            unfinished.run();
            request.get(2, TimeUnit.SECONDS);

            assertNull(outputBoundary.errorMessage);
            ViewNutritionOutputData result = outputBoundary.outputData;
            assertFalse(result.isTotalComplete());
            assertNutrition(result.getTotalNutrition(), 100.0, 10.0, 20.0, 5.0);
            assertEquals(DataStatus.AVAILABLE,
                    result.getIngredientBreakdown().get(0).getStatus());
            IngredientBreakdown failed = result.getIngredientBreakdown().get(1);
            assertEquals(DataStatus.NOT_AVAILABLE, failed.getStatus());
            assertEquals("Nutrition lookup failed.", failed.getTemporaryIssue());
            assertUnavailable(failed.getContribution());
            assertEquals(1, dataAccess.findCalls.get());
        }
        finally {
            caller.shutdownNow();
        }
    }

    @Test
    void testMissingRecipeFailsWithoutSubmittingLookups() {
        List<Runnable> queued = new ArrayList<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                new FakeNutritionDataAccess(), outputBoundary, queued::add, LOOKUP_TIMEOUT);

        interactor.execute(null);
        assertEquals(0L, outputBoundary.errorRequestId);
        assertEquals("Select a recipe before viewing nutrition.", outputBoundary.errorMessage);
        interactor.execute(new ViewNutritionInputData(83L, null));
        assertEquals(83L, outputBoundary.errorRequestId);
        assertEquals("Select a recipe before viewing nutrition.", outputBoundary.errorMessage);
        assertNull(outputBoundary.outputData);
        assertTrue(queued.isEmpty());
    }

    @Test
    void testImportedRecipePreservesServingDefaultAndEstimatedLookupResults() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess() {
            @Override
            public Optional<Ingredient> findRecipePortion(
                    String recipeId, Ingredient item, Integer knownServings) {
                assertNull(knownServings);
                return "side".equals(item.getName())
                        ? Optional.of(ingredient("rice", 100.0, "g")) : Optional.empty();
            }
        };
        dataAccess.addNutrition("rice", new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, true, null));
        dataAccess.addNutrition("oil", new IngredientNutritionData(
                900.0, 0.0, 0.0, 100.0, false, null, Map.of(), false, 0.9));
        Recipe recipe = new Recipe(IMPORTED_RECIPE_ID, "Imported recipe", List.of(
                ingredient("side", null, "to serve"), ingredient("oil", 1.0, "tbsp")),
                List.of("Cook"), null, null);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertEquals(4, output.getServings());
        assertEquals(ServingProvenance.DEFAULTED, output.getServingProvenance());
        assertTrue(output.getNotes().contains("TheMealDB has no serving count. Assuming 4 servings."));
        assertStatusCounts(output, 0, 2, 0);
        assertTrue(output.getIngredientBreakdown().get(0).getNote()
                .contains("estimated weight and estimated nutrition data"));
        assertTrue(output.getIngredientBreakdown().get(1).getNote()
                .contains("documented food-category average weight"));
    }

    @Test
    void testLookupResultsReuseOnlyCompatibleDocumentedVolumeWeights() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("sauce", new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false, null,
                Map.of("tsp", 4.0, "cup", 100.0, "pc", 10.0)));
        dataAccess.addNutrition("broth", new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false, null,
                Map.of("tsp", 5.0, "cup", 25.0)));
        Recipe recipe = recipe(List.of(ingredient("sauce", 1.0, "tbsp"),
                ingredient("broth", 1.0, "fl oz")), 1);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertStatusCounts(output, 1, 0, 1);
        assertEquals(4.0 * Ingredient.millilitresPerUnit("tbsp")
                        / Ingredient.millilitresPerUnit("tsp"),
                output.getTotalNutrition().getCaloriesKcal(), TOLERANCE);
        assertFalse(output.isTotalComplete());
    }

    @Test
    void testDeadlinePreservesAlreadyCompletedNutrition() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(100.0, 10.0, 20.0, 5.0));
        List<Runnable> queued = new ArrayList<>();
        AtomicInteger submissions = new AtomicInteger();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(dataAccess, outputBoundary, task -> {
            if (submissions.getAndIncrement() == 0) {
                task.run();
            }
            else {
                queued.add(task);
            }
        }, Duration.ZERO);

        interactor.execute(new ViewNutritionInputData(77L, recipe(List.of(
                ingredient("rice", 150.0, "g"), ingredient("beans", 100.0, "g")), 2)));

        assertNull(outputBoundary.errorMessage);
        ViewNutritionOutputData result = outputBoundary.outputData;
        assertFalse(result.isTotalComplete());
        assertNutrition(result.getTotalNutrition(), 150.0, 15.0, 30.0, 7.5);
        assertNutrition(result.getPerServingNutrition(), 75.0, 7.5, 15.0, 3.75);
        IngredientBreakdown timedOut = result.getIngredientBreakdown().get(1);
        assertEquals("Nutrition lookup timed out.", timedOut.getTemporaryIssue());
        assertUnavailable(timedOut.getContribution());
        queued.get(0).run();
        assertEquals(1, dataAccess.findCalls.get());
    }

    @Test
    void testPortionFailureKeepsValidReferenceWeightAndMarksTheLimitation() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("milk", nutrition(100.0, 10.0, 20.0, 5.0)
                .withPortionLookupFailure());
        dataAccess.addEstimatedWeight("milk", 240.0);
        ViewNutritionOutputData result = execute(recipe(List.of(
                ingredient("milk", 1.0, "cup")), 2), dataAccess);

        IngredientBreakdown row = result.getIngredientBreakdown().get(0);
        assertEquals(DataStatus.AVAILABLE, row.getStatus());
        assertEquals("Some portion details could not be loaded.", row.getTemporaryIssue());
        assertTrue(result.isTotalComplete());
        assertNutrition(result.getTotalNutrition(), 240.0, 24.0, 48.0, 12.0);
    }

    @Test
    void testInjectedDeadlineCancelsQueuedLookup() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        List<Runnable> queued = new ArrayList<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                dataAccess, outputBoundary, queued::add, Duration.ZERO);

        interactor.execute(new ViewNutritionInputData(77L,
                recipe(List.of(ingredient("rice", 100.0, "g")), 1)));

        assertNull(outputBoundary.outputData);
        assertEquals("Nutrition lookup timed out. Check your connection and try again.",
                outputBoundary.errorMessage);
        assertEquals(1, queued.size());
        queued.get(0).run();
        assertEquals(0, dataAccess.findCalls.get());
    }

    @Test
    void testRejectedSubmissionCancelsPreviouslyQueuedLookup() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        List<Runnable> queued = new ArrayList<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(dataAccess, outputBoundary, task -> {
            if (!queued.isEmpty()) {
                throw new RejectedExecutionException("Lookup pool closed");
            }
            queued.add(task);
        }, LOOKUP_TIMEOUT);

        interactor.execute(new ViewNutritionInputData(78L, recipe(List.of(
                ingredient("rice", 100.0, "g"), ingredient("beans", 100.0, "g")), 1)));

        assertNull(outputBoundary.outputData);
        assertEquals("Nutrition information could not be retrieved.", outputBoundary.errorMessage);
        assertEquals(1, queued.size());
        queued.get(0).run();
        assertEquals(0, dataAccess.findCalls.get());
    }

    @Test
    void testAlreadyInterruptedRequestDoesNotSubmitLookups() throws Exception {
        List<Runnable> queued = new ArrayList<>();
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                new FakeNutritionDataAccess(), outputBoundary, queued::add, LOOKUP_TIMEOUT);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> interrupted = caller.submit(() -> {
                Thread.currentThread().interrupt();
                interactor.execute(new ViewNutritionInputData(79L,
                        recipe(List.of(ingredient("rice", 100.0, "g")), 1)));
                return Thread.currentThread().isInterrupted();
            });
            assertTrue(interrupted.get(5, TimeUnit.SECONDS));
            assertTrue(queued.isEmpty());
            assertNull(outputBoundary.outputData);
            assertNull(outputBoundary.errorMessage);
        }
        finally {
            caller.shutdownNow();
        }
    }

    @Test
    void testReplacementSkipsCanceledWorkAndReusesRunningLookup() throws Exception {
        LinkedBlockingQueue<Runnable> queued = new LinkedBlockingQueue<>();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        AtomicReference<Thread> requestThread = new AtomicReference<>();
        AtomicInteger skippedIngredientCalls = new AtomicInteger();
        AtomicInteger sharedLoads = new AtomicInteger();
        Map<String, IngredientNutritionData> cache = new ConcurrentHashMap<>();
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess() {
            @Override
            public Optional<IngredientNutritionData> findNutrition(String name) {
                if ("canceled".equals(name)) {
                    skippedIngredientCalls.incrementAndGet();
                    return Optional.empty();
                }
                return Optional.of(cache.computeIfAbsent(name, ignored -> {
                    sharedLoads.incrementAndGet();
                    started.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Test did not release the lookup");
                        }
                    }
                    catch (InterruptedException exception) {
                        interrupted.countDown();
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(exception);
                    }
                    return nutrition(100.0, 10.0, 20.0, 5.0);
                }));
            }
        };
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = createInteractor(
                dataAccess, outputBoundary, queued::add, LOOKUP_TIMEOUT);
        ExecutorService caller = Executors.newSingleThreadExecutor();
        ExecutorService lookupWorker = Executors.newSingleThreadExecutor();
        try {
            Future<Boolean> first = caller.submit(() -> {
                requestThread.set(Thread.currentThread());
                interactor.execute(new ViewNutritionInputData(80L, recipe(List.of(
                        ingredient("rice", 100.0, "g"), ingredient("canceled", 100.0, "g")), 1)));
                return Thread.currentThread().isInterrupted();
            });
            Future<?> sharedLookup = lookupWorker.submit(takeLookup(queued));
            Runnable canceledLookup = takeLookup(queued);
            assertTrue(started.await(5, TimeUnit.SECONDS));
            requestThread.get().interrupt();
            assertTrue(first.get(5, TimeUnit.SECONDS));
            assertNull(outputBoundary.outputData);
            assertNull(outputBoundary.errorMessage);

            Future<?> second = caller.submit(() -> interactor.execute(new ViewNutritionInputData(
                    81L, recipe(List.of(ingredient("rice", 200.0, "g")), 1))));
            Future<?> skipped = lookupWorker.submit(canceledLookup);
            Future<?> replacement = lookupWorker.submit(takeLookup(queued));
            release.countDown();
            sharedLookup.get(5, TimeUnit.SECONDS);
            skipped.get(5, TimeUnit.SECONDS);
            replacement.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);

            assertEquals(1, interrupted.getCount());
            assertEquals(1, sharedLoads.get());
            assertEquals(0, skippedIngredientCalls.get());
            assertNull(outputBoundary.errorMessage);
            assertEquals(81L, outputBoundary.outputData.getRequestId());
            assertNutrition(outputBoundary.outputData.getTotalNutrition(), 200.0, 20.0, 40.0, 10.0);
        }
        finally {
            release.countDown();
            caller.shutdownNow();
            lookupWorker.shutdownNow();
        }
    }

    private static Runnable takeLookup(LinkedBlockingQueue<Runnable> queued) throws InterruptedException {
        Runnable lookup = queued.poll(5, TimeUnit.SECONDS);
        assertNotNull(lookup);
        return lookup;
    }

    @Test
    void testExplicitMassDescriptionRemainsAvailableAndPreservesIngredientData() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Chicken", nutrition(100.0, 10.0, 20.0, 5.0));
        Ingredient ingredient = ingredient("Chicken", 450.0, "grams Boneless skin");

        ViewNutritionOutputData output = execute(
                recipe(List.of(ingredient), 1), dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.AVAILABLE, breakdown.getStatus());
        assertFalse(breakdown.isEstimatedWeight());
        assertEquals(450.0, breakdown.getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals("g", breakdown.getUnit());
        assertEquals("Chicken", ingredient.getName());
        assertEquals(450.0, ingredient.getQuantity());
        assertEquals("grams Boneless skin", ingredient.getUnit());
    }

    @Test
    void testSupportedHouseholdUnitIsAvailableAndNormalizedForDisplay() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addEstimatedWeight("Ginger", 6.0);
        dataAccess.addNutrition("Ginger", nutrition(100.0, 10.0, 20.0, 5.0));
        Ingredient ingredient = ingredient(
                "Ginger", 1.0, "tablespoons finely chopped");

        ViewNutritionOutputData output = execute(
                recipe(List.of(ingredient), 1), dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.AVAILABLE, breakdown.getStatus());
        assertFalse(breakdown.isEstimatedWeight());
        assertEquals("tbsp", breakdown.getUnit());
        assertEquals("tbsp", dataAccess.lastEstimatedUnit);
        assertEquals("tablespoons finely chopped", ingredient.getUnit());
    }

    @Test
    void testUsdaFoodSpecificHouseholdPortionIsAvailable() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Flour", new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false, "USDA source.",
                Map.of("cup", 120.0)));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("Flour", 0.5, "cup")), 1), dataAccess);
        IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.AVAILABLE, row.getStatus());
        assertFalse(row.isEstimatedWeight());
        assertEquals(60.0, row.getContribution().getCaloriesKcal(), TOLERANCE);
    }

    @Test
    void testSeasoningDefaultsUseOneSixteenthTeaspoonAndRemainEstimated() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Salt", new IngredientNutritionData(
                100.0, 0.0, 0.0, 0.0, false, "USDA source.",
                Map.of("tsp", 6.0), true));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("Salt", null, "to taste"),
                ingredient("Salt", 2.0, "pinch")), 1), dataAccess);

        assertStatusCounts(output, 0, 2, 0);
        assertEquals(0.375, output.getIngredientBreakdown().get(0)
                .getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals(0.75, output.getIngredientBreakdown().get(1)
                .getContribution().getCaloriesKcal(), TOLERANCE);
    }

    @Test
    void seasoningRequestsTeaspoonPortionWhileMeasuredFoodUsesOrdinaryLookup() {
        final AtomicReference<Set<String>> seasoningPortions = new AtomicReference<>();
        final NutritionDataAccessInterface dataAccess = new NutritionDataAccessInterface() {
            @Override
            public Optional<IngredientNutritionData> findNutrition(String name) {
                assertEquals("Rice", name);
                return Optional.of(nutrition(100.0, 10.0, 20.0, 5.0));
            }

            @Override
            public Optional<IngredientNutritionData> findSeasoningWithPortions(
                    String name, Set<String> requestedUnits) {
                assertEquals("Salt", name);
                seasoningPortions.set(Set.copyOf(requestedUnits));
                return Optional.of(new IngredientNutritionData(
                        0.0, 0.0, 0.0, 0.0, false, null, Map.of("tsp", 6.0), true));
            }
        };
        final Recipe recipe = recipe(List.of(ingredient("Rice", 100.0, "g"),
                ingredient("Salt", null, "to taste")), 2);
        final CapturingOutputBoundary presenter = new CapturingOutputBoundary();
        createInteractor(dataAccess, presenter, Runnable::run, LOOKUP_TIMEOUT)
                .execute(new ViewNutritionInputData(recipe));

        assertEquals(Set.of("tsp"), seasoningPortions.get());
        final ViewNutritionOutputData output = presenter.outputData;
        assertNotNull(output);
        assertNutrition(output.getTotalNutrition(), 100.0, 10.0, 20.0, 5.0);
        assertEquals(DataStatus.AVAILABLE, output.getIngredientBreakdown().get(0).getStatus());
        assertEquals(DataStatus.ESTIMATED, output.getIngredientBreakdown().get(1).getStatus());
        assertTrue(output.isTotalComplete());
    }

    @Test
    void testPackagingUnitsRemainUnavailableWithoutInventedWeights() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Tomatoes",
                nutrition(20.0, 1.0, 4.0, 0.2));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("Tomatoes", 1.0, "can")), 1), dataAccess);

        assertEquals(DataStatus.NOT_AVAILABLE,
                output.getIngredientBreakdown().get(0).getStatus());
        assertEquals(1, dataAccess.portionFindCalls.get());
    }

    @Test
    void testConcreteCountUnitInIngredientNameUsesExistingReferenceWeight() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addEstimatedWeight("Garlic", 9.0);
        dataAccess.addNutrition("Garlic",
                nutrition(100.0, 10.0, 20.0, 5.0));
        Ingredient ingredient = ingredient(
                "Garlic Cloves", 3.0, "unspecified");

        ViewNutritionOutputData output = execute(
                recipe(List.of(ingredient), 1), dataAccess);
        IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.ESTIMATED, row.getStatus());
        assertEquals("clove", row.getUnit());
        assertTrue(row.isEstimatedWeight());
        assertEquals(9.0, row.getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals("Garlic", dataAccess.lastLookupName);
        assertEquals("Garlic Cloves", ingredient.getName());
        assertEquals("unspecified", ingredient.getUnit());
        assertTrue(row.getNote().contains("documented typical portion"));
    }

    @Test
    void testUnitlessNumericCountUsesUnambiguousFoodSpecificPortion() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("Courgettes", new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false, "USDA source.",
                Map.of("pc", 200.0)));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("Courgettes", 4.0, "unspecified")), 1), dataAccess);
        IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.ESTIMATED, row.getStatus());
        assertEquals("pc", row.getUnit());
        assertTrue(row.isEstimatedWeight());
        assertEquals(800.0, row.getContribution().getCaloriesKcal(), TOLERANCE);
    }

    @Test
    void testUnitlessMassFoodWithoutCountEvidenceRemainsUnavailable() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("flour",
                nutrition(364.0, 10.0, 76.0, 1.0));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("flour", 3.0, "unspecified")), 1), dataAccess);
        IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.NOT_AVAILABLE, row.getStatus());
        assertUnavailable(row.getContribution());
        assertEquals("pc", row.getUnit());
    }

    @Test
    void testNonSeasoningNonQuantitativeMeasurementRemainsUnavailable() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("salt", nutrition(0.0, 0.0, 0.0, 0.0));

        ViewNutritionOutputData output = execute(recipe(List.of(
                ingredient("salt", null, "to taste")), 1), dataAccess);

        IngredientBreakdown row = output.getIngredientBreakdown().get(0);
        assertEquals(DataStatus.NOT_AVAILABLE, row.getStatus());
        assertEquals("No documented weight is available for salt.", row.getNote());
        assertEquals(1, dataAccess.findCalls.get());
    }

    @Test
    void testFourRecordedRealRecipeFixturesKeepConservativeStatuses() {
        final FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        addCompleteNutrition(dataAccess, "Chicken", "Ginger", "Garlic",
                "Soy sauce", "Sake", "Granulated sugar", "Potato starch",
                "Vegetable oil", "Lemon", "Aubergine", "Courgettes",
                "Yellow Pepper", "Tomato", "Olive Oil", "Basil", "Onion",
                "Red Wine Vinegar", "Sugar", "Mussels", "Prawns", "Saffron",
                "Paprika", "Monkfish", "Baby Squid", "Fish Stock", "Tomatoes",
                "Parsley", "Butter", "Plain Flour", "Dry White Wine",
                "Beef Stock", "Bread", "Gruyère");
        dataAccess.addNutrition("Courgettes", portionNutrition("pc", 196.0));
        dataAccess.addNutrition("Prawns", portionNutrition("pc", 12.0));
        dataAccess.addNutrition("Bread", portionNutrition("slice", 30.0));

        dataAccess.addEstimatedWeight("Ginger", 6.0);
        dataAccess.addEstimatedWeight("Garlic", 3.0);
        dataAccess.addEstimatedWeight("Soy sauce", 32.0);
        dataAccess.addEstimatedWeight("Granulated sugar", 8.4);
        dataAccess.addEstimatedWeight("Vegetable oil", 218.0 / 3.0);
        ViewNutritionOutputData karaage = execute(recipe(List.of(
                ingredient("Chicken", 450.0, "grams Boneless skin"),
                ingredient("Ginger", 1.0, "tbsp"),
                ingredient("Garlic", 1.0, "clove"),
                ingredient("Soy sauce", 2.0, "tbsp"),
                ingredient("Sake", 1.0, "tbsp"),
                ingredient("Granulated sugar", 2.0, "tsp"),
                ingredient("Potato starch", 1.0 / 3.0, "cup"),
                ingredient("Vegetable oil", 1.0 / 3.0, "cup"),
                ingredient("Lemon", 1.0 / 3.0, "cup")), 4), dataAccess);
        assertStatusCounts(karaage, 5, 1, 3);

        dataAccess.addEstimatedWeight("Olive Oil", 68.0);
        dataAccess.addEstimatedWeight("Onion", 110.0);
        dataAccess.addEstimatedWeight("Garlic", 9.0);
        dataAccess.addEstimatedWeight("Sugar", 4.2);
        ViewNutritionOutputData ratatouille = execute(recipe(List.of(
                ingredient("Aubergine", 2.0, "large"),
                ingredient("Courgettes", 4.0, "unspecified"),
                ingredient("Yellow Pepper", 2.0, "unspecified"),
                ingredient("Tomato", 4.0, "large"),
                ingredient("Olive Oil", 5.0, "tbsp"),
                ingredient("Basil", null, "Bunch"),
                ingredient("Onion", 1.0, "medium"),
                ingredient("Garlic Clove", 3.0, "unspecified"),
                ingredient("Red Wine Vinegar", 1.0, "tsp"),
                ingredient("Sugar", 1.0, "tsp")), 4), dataAccess);
        assertStatusCounts(ratatouille, 2, 3, 5);

        dataAccess.addEstimatedWeight("Olive Oil", 68.0);
        dataAccess.addEstimatedWeight("Garlic", 9.0);
        ViewNutritionOutputData seafoodFideua = execute(recipe(List.of(
                ingredient("Mussels", 400.0, "g"),
                ingredient("Prawns", 8.0, "unspecified"),
                ingredient("Saffron", 2.0, "pinches"),
                ingredient("Vermicelli Pasta", 350.0, "g"),
                ingredient("Olive Oil", 5.0, "tbsp"),
                ingredient("Onions", 1.0, "large"),
                ingredient("Garlic", 3.0, "clove"),
                ingredient("Paprika", 2.0, "tbsp"),
                ingredient("Monkfish", 1.0, "tail"),
                ingredient("Baby Squid", 4.0, "unspecified"),
                ingredient("Fish Stock", 650.0, "ml"),
                ingredient("Tomatoes", 2.0, "large"),
                ingredient("Lemon", null, "Juice of 1"),
                ingredient("Parsley", null, "Topping")), 4), dataAccess);
        assertStatusCounts(seafoodFideua, 2, 2, 10);

        dataAccess.addEstimatedWeight("Olive Oil", 13.5);
        dataAccess.addEstimatedWeight("Sugar", 4.2);
        dataAccess.addEstimatedWeight("Garlic", 12.0);
        ViewNutritionOutputData frenchOnionSoup = execute(recipe(List.of(
                ingredient("Butter", 50.0, "g"),
                ingredient("Olive Oil", 1.0, "tbsp"),
                ingredient("Onion", 1.0, "kg"),
                ingredient("Sugar", 1.0, "tsp"),
                ingredient("Garlic Clove", 4.0, "unspecified"),
                ingredient("Plain Flour", 2.0, "tbsp"),
                ingredient("Dry White Wine", 250.0, "ml"),
                ingredient("Beef Stock", 1.0, "l"),
                ingredient("Bread", 4.0, "unspecified"),
                ingredient("Gruyère", 140.0, "g")), 4), dataAccess);
        // An unspecified bread count cannot borrow a slice weight.
        assertStatusCounts(frenchOnionSoup, 5, 1, 4);
    }

    @Test
    void testUnknownIngredientQuantity() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("salt", nutrition(0.0, 0.0, 0.0, 0.0));
        Recipe recipe = recipe(List.of(ingredient("salt", null, "g")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.NOT_AVAILABLE, breakdown.getStatus());
        assertUnavailable(breakdown.getContribution());
        assertTrue(breakdown.getNote().contains("unknown quantity"));
    }

    @Test
    void testKnownVolumeWithoutDocumentedWeight() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("flour", nutrition(100.0, 10.0, 20.0, 5.0));
        Recipe recipe = recipe(List.of(ingredient("flour", 1.0, "cup")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.NOT_AVAILABLE, breakdown.getStatus());
        assertUnavailable(breakdown.getContribution());
        assertEquals("No documented weight is available for flour.", breakdown.getNote());
    }

    @Test
    void testExplicitEstimatedIngredientWeight() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addEstimatedWeight("onion", 100.0);
        dataAccess.addNutrition("onion", nutrition(40.0, 1.0, 9.0, 0.1));
        Recipe recipe = recipe(List.of(ingredient("onion", 1.0, "item")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.ESTIMATED, breakdown.getStatus());
        assertTrue(breakdown.isEstimatedWeight());
        assertFalse(breakdown.isEstimatedNutritionData());
        assertTrue(output.containsEstimates());
        assertTrue(breakdown.getNote().contains("documented typical portion"));
    }

    @Test
    void testEstimatedNutritionSourceIsSeparateFromEstimatedWeight() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("beans",
                new IngredientNutritionData(120.0, 8.0, 20.0, 1.0,
                        true, "Reference value."));
        Recipe recipe = recipe(List.of(ingredient("beans", 100.0, "g")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.ESTIMATED, breakdown.getStatus());
        assertFalse(breakdown.isEstimatedWeight());
        assertTrue(breakdown.isEstimatedNutritionData());
        assertTrue(output.containsEstimates());
        assertTrue(breakdown.getNote().contains("estimated nutrition data"));
    }

    @Test
    void testUnsupportedMeasurementKeepsItsOwnExplanation() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        Recipe recipe = recipe(List.of(ingredient("flour", 1.0, "cartload")), 2);
        IngredientBreakdown row = execute(recipe, dataAccess).getIngredientBreakdown().get(0);

        assertEquals(DataStatus.NOT_AVAILABLE, row.getStatus());
        assertEquals("flour uses an unsupported weight unit.", row.getNote());
        assertNull(row.getTemporaryIssue());
        assertEquals(0, dataAccess.findCalls.get());
    }

    @Test
    void testMissingNutritionData() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        Recipe recipe = recipe(List.of(ingredient("saffron", 10.0, "g")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(DataStatus.NOT_AVAILABLE, breakdown.getStatus());
        assertUnavailable(breakdown.getContribution());
        assertEquals("No matching food was found for saffron.", breakdown.getNote());
        assertNull(breakdown.getTemporaryIssue());
    }

    @Test
    void testApiFailureStillUsesFailureOutput() {
        NutritionDataAccessInterface failingDataAccess = name -> {
            throw new IllegalStateException("USDA unavailable");
        };
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor =
                createInteractor(failingDataAccess, outputBoundary, Runnable::run, LOOKUP_TIMEOUT);

        interactor.execute(new ViewNutritionInputData(75L,
                recipe(List.of(ingredient("rice", 100.0, "g")), 1)));

        assertNull(outputBoundary.outputData);
        assertEquals("Nutrition information could not be retrieved.",
                outputBoundary.errorMessage);
    }

    @Test
    void testMissingNutrientFieldsRemainUnavailable() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("peas",
                new IngredientNutritionData(100.0, null, 20.0, null,
                        false, null));
        Recipe recipe = recipe(List.of(ingredient("peas", 100.0, "g")), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);
        IngredientBreakdown breakdown = output.getIngredientBreakdown().get(0);

        assertEquals(100.0, output.getTotalNutrition().getCaloriesKcal(), TOLERANCE);
        assertNull(output.getTotalNutrition().getProteinG());
        assertEquals(20.0, output.getTotalNutrition().getCarbohydratesG(), TOLERANCE);
        assertNull(output.getTotalNutrition().getFatG());
        assertEquals(DataStatus.NOT_AVAILABLE, breakdown.getStatus());
        assertFalse(output.isTotalComplete());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void testEachMissingNutrientRemainsAbsentFromRecipeAndServingTotals(int missing) {
        Double[] values = {100.0, 10.0, 20.0, 5.0};
        values[missing] = null;
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("peas", new IngredientNutritionData(
                values[0], values[1], values[2], values[3], false, null));
        ViewNutritionOutputData result = execute(recipe(List.of(
                ingredient("peas", 200.0, "g")), 2), dataAccess);

        NutritionValues total = result.getTotalNutrition();
        NutritionValues perServing = result.getPerServingNutrition();
        Double[] totals = {total.getCaloriesKcal(), total.getProteinG(),
                total.getCarbohydratesG(), total.getFatG()};
        Double[] perServingValues = {perServing.getCaloriesKcal(), perServing.getProteinG(),
                perServing.getCarbohydratesG(), perServing.getFatG()};
        for (int index = 0; index < values.length; index++) {
            assertEquals(values[index], perServingValues[index]);
            assertEquals(index == missing ? null : values[index] * 2.0, totals[index]);
        }
        assertFalse(result.isTotalComplete());
        assertNull(result.getIngredientBreakdown().get(0).getTemporaryIssue());
    }

    @Test
    void testPartiallyAvailableNutritionIsIncomplete() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("rice", nutrition(100.0, 10.0, 20.0, 5.0));
        Recipe recipe = recipe(List.of(
                ingredient("rice", 100.0, "g"),
                ingredient("mystery spice", 10.0, "g")
        ), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNutrition(output.getTotalNutrition(), 100.0, 10.0, 20.0, 5.0);
        assertFalse(output.isTotalComplete());
        assertTrue(output.getTotalNutrition().hasAnyValue());
        assertTrue(output.getNotes().contains(
                "Totals include only available ingredient nutrition and are incomplete."));
    }

    @Test
    void estimateSourceWithoutAnyNutrientsDoesNotMarkTheRecipeEstimated() {
        final FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("peas", new IngredientNutritionData(
                null, null, null, null, true, "Estimated source"));

        final ViewNutritionOutputData output = execute(
                recipe(List.of(ingredient("peas", 100.0, "g")), 2), dataAccess);
        final IngredientBreakdown row = output.getIngredientBreakdown().get(0);

        assertTrue(row.isEstimatedNutritionData());
        assertEquals(DataStatus.NOT_AVAILABLE, row.getStatus());
        assertUnavailable(row.getContribution());
        assertUnavailable(output.getTotalNutrition());
        assertFalse(output.containsEstimates());
        assertFalse(output.isTotalComplete());
        assertFalse(output.isPerServingAvailable());
    }

    @Test
    void testNoUsableNutritionData() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        Recipe recipe = recipe(List.of(
                ingredient("unknown amount", null, "g"),
                ingredient("unmatched food", 100.0, "g")
        ), 2);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertUnavailable(output.getTotalNutrition());
        assertFalse(output.getTotalNutrition().hasAnyValue());
        assertFalse(output.isTotalComplete());
        assertTrue(output.getNotes().contains(
                "No usable nutrition data is available for this recipe."));
    }

    @Test
    void testNullServingsKeepsTotalButNotPerServing() {
        FakeNutritionDataAccess dataAccess = new FakeNutritionDataAccess();
        dataAccess.addNutrition("tofu", nutrition(100.0, 10.0, 5.0, 4.0));
        Recipe recipe = recipe(List.of(ingredient("tofu", 200.0, "g")), null);

        ViewNutritionOutputData output = execute(recipe, dataAccess);

        assertNutrition(output.getTotalNutrition(), 200.0, 20.0, 10.0, 8.0);
        assertTrue(output.isTotalComplete());
        assertFalse(output.isPerServingAvailable());
        assertUnavailable(output.getPerServingNutrition());
        assertTrue(output.getNotes().contains(
                "Per-serving nutrition is unavailable because the serving count is unknown."));
    }

    private static void addCompleteNutrition(FakeNutritionDataAccess dataAccess,
                                             String... ingredientNames) {
        for (String ingredientName : ingredientNames) {
            dataAccess.addNutrition(ingredientName,
                    nutrition(100.0, 10.0, 20.0, 5.0));
        }
    }

    private static IngredientNutritionData portionNutrition(
            String unit, double grams) {
        return new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false,
                "Recorded candidate.", Map.of(unit, grams));
    }

    private static void assertStatusCounts(ViewNutritionOutputData output,
                                           long available, long estimated,
                                           long unavailable) {
        assertEquals(available, output.getIngredientBreakdown().stream()
                .filter(row -> row.getStatus() == DataStatus.AVAILABLE).count());
        assertEquals(estimated, output.getIngredientBreakdown().stream()
                .filter(row -> row.getStatus() == DataStatus.ESTIMATED).count());
        assertEquals(unavailable, output.getIngredientBreakdown().stream()
                .filter(row -> row.getStatus() == DataStatus.NOT_AVAILABLE).count());
    }

    private static ViewNutritionOutputData execute(
            Recipe recipe, FakeNutritionDataAccess dataAccess) {
        CapturingOutputBoundary outputBoundary = new CapturingOutputBoundary();
        ViewNutritionInteractor interactor = new ViewNutritionInteractor(
                dataAccess, outputBoundary, Runnable::run, LOOKUP_TIMEOUT,
                SERVING_RESOLVER, new IngredientWeightResolver(dataAccess));

        interactor.execute(new ViewNutritionInputData(73L, recipe));

        assertNull(outputBoundary.errorMessage);
        assertNotNull(outputBoundary.outputData);
        assertEquals(73L, outputBoundary.outputData.getRequestId());
        return outputBoundary.outputData;
    }

    private static ViewNutritionInteractor createInteractor(
            NutritionDataAccessInterface dataAccess,
            ViewNutritionOutputBoundary output, Executor executor,
            Duration lookupTimeout) {
        IngredientWeightLookup weightLookup = new IngredientWeightLookup() { };
        return new ViewNutritionInteractor(dataAccess, output, executor,
                lookupTimeout, SERVING_RESOLVER,
                new IngredientWeightResolver(weightLookup));
    }

    private static Recipe recipe(List<Ingredient> ingredients, Integer servings) {
        return recipeWithInstructions(ingredients, servings, List.of("Cook"));
    }

    private static Recipe recipeWithInstructions(List<Ingredient> ingredients,
                                                 Integer servings,
                                                 List<String> instructions) {
        return new Recipe(
                "recipe-1",
                "Test Recipe",
                ingredients,
                instructions,
                null,
                servings
        );
    }

    private static Ingredient ingredient(String name, Double quantity, String unit) {
        return new Ingredient(name, quantity, unit);
    }

    private static IngredientNutritionData nutrition(
            Double calories, Double protein, Double carbohydrates, Double fat) {
        return new IngredientNutritionData(
                calories, protein, carbohydrates, fat, false, null);
    }

    private static void assertNutrition(NutritionValues values, double calories,
                                        double protein, double carbohydrates, double fat) {
        assertEquals(calories, values.getCaloriesKcal(), TOLERANCE);
        assertEquals(protein, values.getProteinG(), TOLERANCE);
        assertEquals(carbohydrates, values.getCarbohydratesG(), TOLERANCE);
        assertEquals(fat, values.getFatG(), TOLERANCE);
    }

    private static void assertUnavailable(NutritionValues values) {
        assertNull(values.getCaloriesKcal());
        assertNull(values.getProteinG());
        assertNull(values.getCarbohydratesG());
        assertNull(values.getFatG());
    }

    private static class FakeNutritionDataAccess
            implements NutritionDataAccessInterface, IngredientWeightLookup {
        private final Map<String, IngredientNutritionData> nutritionByName =
                new HashMap<>();
        private final Map<String, Double> estimatedWeightByName = new HashMap<>();
        private final AtomicInteger findCalls = new AtomicInteger();
        private final AtomicInteger portionFindCalls = new AtomicInteger();
        private String lastEstimatedUnit;
        private String lastLookupName;

        void addNutrition(String ingredientName, IngredientNutritionData nutritionData) {
            nutritionByName.put(ingredientName, nutritionData);
        }

        void addEstimatedWeight(String ingredientName, double weightInGrams) {
            estimatedWeightByName.put(ingredientName, weightInGrams);
        }

        @Override
        public Optional<IngredientNutritionData> findNutrition(String ingredientName) {
            findCalls.incrementAndGet();
            lastLookupName = ingredientName;
            return Optional.ofNullable(nutritionByName.get(ingredientName));
        }

        @Override
        public Optional<IngredientNutritionData> findNutritionWithPortions(
                String ingredientName, Set<String> requestedUnits) {
            portionFindCalls.incrementAndGet();
            return findNutrition(ingredientName);
        }

        @Override
        public Optional<Double> estimateWeightInGrams(
                Ingredient ingredient, Optional<String> selectedFoodIdentity) {
            lastEstimatedUnit = ingredient.getUnit();
            return Optional.ofNullable(estimatedWeightByName.get(ingredient.getName()));
        }
    }

    private static class BlockingNutritionDataAccess
            implements NutritionDataAccessInterface {
        private final AtomicInteger activeRequests = new AtomicInteger();
        private final AtomicInteger maximumConcurrent = new AtomicInteger();
        private final CountDownLatch firstBatchStarted = new CountDownLatch(3);
        private final CountDownLatch releaseRequests = new CountDownLatch(1);

        @Override
        public Optional<IngredientNutritionData> findNutrition(String ingredientName) {
            final int active = activeRequests.incrementAndGet();
            maximumConcurrent.accumulateAndGet(active, Math::max);
            firstBatchStarted.countDown();
            try {
                if (!releaseRequests.await(2, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to release lookup.");
                }
                return Optional.of(nutrition(100.0, 10.0, 20.0, 5.0));
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Lookup was interrupted.", exception);
            }
            finally {
                activeRequests.decrementAndGet();
            }
        }
    }

    private static class CapturingOutputBoundary
            implements ViewNutritionOutputBoundary {
        private ViewNutritionOutputData outputData;
        private long errorRequestId;
        private String errorMessage;

        @Override
        public void prepareSuccessView(ViewNutritionOutputData outputData) {
            this.outputData = outputData;
        }

        @Override
        public void prepareFailView(long requestId, String errorMessage) {
            this.errorRequestId = requestId;
            this.errorMessage = errorMessage;
        }
    }
}
