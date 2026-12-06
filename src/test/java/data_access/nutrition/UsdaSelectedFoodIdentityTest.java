package data_access.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Ingredient;
import entity.Recipe;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.IngredientWeightResolver;
import use_case.view_nutrition.ServingResolver;
import use_case.view_nutrition.ViewNutritionInputData;
import use_case.view_nutrition.ViewNutritionInteractor;
import use_case.view_nutrition.ViewNutritionOutputBoundary;
import use_case.view_nutrition.ViewNutritionOutputData;
import use_case.view_nutrition.ViewNutritionOutputData.DataStatus;
import use_case.view_nutrition.ViewNutritionOutputData.IngredientBreakdown;

class UsdaSelectedFoodIdentityTest {

    private static final long ORDINARY_ID = 2512381L;
    private static final long SEASONING_ID = 168878L;
    private static final Ingredient RICE_CUP = new Ingredient("rice", 1.0, "cup");
    private static final double TOLERANCE = 0.000_001;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void weightsFollowEachSelectedFoodInEitherLookupOrder(boolean seasoningFirst) {
        AtomicInteger searches = new AtomicInteger();
        UsdaNutritionDataAccess adapter = riceAdapter(searches);
        IngredientNutritionData ordinary;
        IngredientNutritionData seasoning;
        if (seasoningFirst) {
            seasoning = seasoning(adapter);
            ordinary = ordinary(adapter);
        } else {
            ordinary = ordinary(adapter);
            seasoning = seasoning(adapter);
        }

        assertSelections(adapter, ordinary, seasoning);
        assertSelections(adapter, ordinary(adapter), seasoning(adapter));
        assertTrue(adapter.estimateWeightInGrams(RICE_CUP, Optional.empty()).isEmpty());
        assertEquals(2, searches.get());
    }

    @Test
    void concurrentLookupsForTheSameNameKeepIndependentResults() throws Exception {
        AtomicInteger searches = new AtomicInteger();
        UsdaNutritionDataAccess adapter = riceAdapter(searches);
        ExecutorService callers = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<IngredientNutritionData> ordinary = callers.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return ordinary(adapter);
            });
            Future<IngredientNutritionData> seasoning = callers.submit(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return seasoning(adapter);
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            assertSelections(adapter, ordinary.get(5, TimeUnit.SECONDS),
                    seasoning.get(5, TimeUnit.SECONDS));
            assertSelections(adapter, ordinary(adapter), seasoning(adapter));
            assertEquals(2, searches.get());
        } finally {
            start.countDown();
            callers.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {-1L, ORDINARY_ID})
    void missingRecordOrUnitFallsBackToTheNamedFood(long id) {
        UsdaNutritionDataAccess adapter = new UsdaNutritionDataAccess("test-key",
                (url, body) -> foods(food(id, "Onions, raw", "Foundation", "Vegetables", 40)),
                url -> "{}");
        IngredientNutritionData nutrition = adapter.findNutritionWithPortions(
                "Onion", Set.of("pc")).orElseThrow();
        Ingredient onion = new Ingredient("onion", 1.0, "pc");
        Optional<String> identity = nutrition.getSelectedFoodIdentity();

        assertEquals(id < 0 ? Optional.empty() : Optional.of("fdc:" + id), identity);
        assertEquals(110.0, adapter.estimateWeightInGrams(onion, identity).orElseThrow());
        assertEquals(110.0, adapter.estimateWeightInGrams(onion,
                Optional.of("other-provider:onion")).orElseThrow());
    }

    @Test
    void localNutritionWithoutMatchedRecordHasNoProviderIdentity() {
        UsdaNutritionDataAccess adapter = new UsdaNutritionDataAccess("test-key",
                (url, body) -> foods(), url -> {
            throw new AssertionError("A reference-only result has no detail record");
        });
        IngredientNutritionData nutrition = adapter.findSeasoningWithPortions(
                "Chinese five spice powder", Set.of("tsp")).orElseThrow();

        assertTrue(nutrition.getSelectedFoodIdentity().isEmpty());
        assertTrue(nutrition.isEstimatedNutritionData());
        assertEquals(2.4, nutrition.getPortionWeightG("tsp").orElseThrow());
    }

    @Test
    void equivalentDetailPortionsDoNotReplaceThePrimaryReferenceIdentity() {
        AtomicInteger details = new AtomicInteger();
        UsdaNutritionDataAccess adapter = new UsdaNutritionDataAccess("test-key",
                (url, body) -> riceMatches(), url -> {
            details.incrementAndGet();
            return url.contains("/" + SEASONING_ID + "?")
                    ? new JSONObject().put("foodPortions", new JSONArray()
                    .put(new JSONObject().put("disseminationText", "1 cup")
                            .put("gramWeight", 178))).toString()
                    : "{}";
        });
        IngredientNutritionData data = ordinary(adapter);

        assertEquals(178.0, data.getPortionWeightG("cup").orElseThrow());
        assertEquals(Optional.of("fdc:" + ORDINARY_ID), data.getSelectedFoodIdentity());
        assertEquals(185.0, adapter.estimateWeightInGrams(RICE_CUP,
                data.getSelectedFoodIdentity()).orElseThrow());
        assertEquals(178.0, ordinary(adapter).getPortionWeightG("cup").orElseThrow());
        assertEquals(2, details.get());
    }

    @Test
    void interactorCalculatesEachRowWithItsOwnSelectedFoodReference() {
        String fixture = "food\tmeasure\tvalue\n"
                + "fdc:" + ORDINARY_ID + "\tcup\t185\n"
                + "fdc:" + SEASONING_ID + "\ttsp\t16\n";
        IngredientReferenceStore references = IngredientReferenceStore.load(
                new ByteArrayInputStream(fixture.getBytes(StandardCharsets.UTF_8)));
        UsdaNutritionDataAccess adapter = new UsdaNutritionDataAccess("test-key",
                (url, body) -> riceMatches(), url -> "{}", references);
        AtomicReference<ViewNutritionOutputData> result = new AtomicReference<>();
        ViewNutritionOutputBoundary output = new ViewNutritionOutputBoundary() {
            @Override
            public void prepareSuccessView(ViewNutritionOutputData nutrition) {
                result.set(nutrition);
            }

            @Override
            public void prepareFailView(long requestId, String message) {
                throw new AssertionError(message);
            }
        };
        ViewNutritionInteractor interactor = new ViewNutritionInteractor(
                adapter, output, Runnable::run, Duration.ofSeconds(1),
                new ServingResolver(id -> false), new IngredientWeightResolver(adapter));
        Recipe recipe = new Recipe("fixture", "Rice", List.of(RICE_CUP,
                new Ingredient("RICE", null, "to taste")), List.of("Cook."), null, 2);
        interactor.execute(new ViewNutritionInputData(recipe));

        List<IngredientBreakdown> rows = result.get().getIngredientBreakdown();
        assertEquals(DataStatus.AVAILABLE, rows.get(0).getStatus());
        assertEquals(185.0, rows.get(0).getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals(DataStatus.ESTIMATED, rows.get(1).getStatus());
        assertEquals(2.0, rows.get(1).getContribution().getCaloriesKcal(), TOLERANCE);
        assertEquals(187.0, result.get().getTotalNutrition().getCaloriesKcal(), TOLERANCE);
        assertEquals(18.6, result.get().getTotalNutrition().getProteinG(), TOLERANCE);
        assertEquals(93.5, result.get().getPerServingNutrition().getCaloriesKcal(), TOLERANCE);
    }

    private static void assertSelections(UsdaNutritionDataAccess adapter,
                                         IngredientNutritionData ordinary,
                                         IngredientNutritionData seasoning) {
        assertFalse(ordinary.isSeasoning());
        assertTrue(seasoning.isSeasoning());
        assertEquals(100.0, ordinary.getCaloriesKcalPer100g());
        assertEquals(200.0, seasoning.getCaloriesKcalPer100g());
        assertEquals(Optional.of("fdc:" + ORDINARY_ID), ordinary.getSelectedFoodIdentity());
        assertEquals(Optional.of("fdc:" + SEASONING_ID), seasoning.getSelectedFoodIdentity());
        assertEquals(185.0, adapter.estimateWeightInGrams(RICE_CUP,
                ordinary.getSelectedFoodIdentity()).orElseThrow());
        assertEquals(158.0, adapter.estimateWeightInGrams(RICE_CUP,
                seasoning.getSelectedFoodIdentity()).orElseThrow());
    }

    private static UsdaNutritionDataAccess riceAdapter(AtomicInteger searches) {
        return new UsdaNutritionDataAccess("test-key", (url, body) -> {
            searches.incrementAndGet();
            return riceMatches();
        }, url -> "{}");
    }

    private static IngredientNutritionData ordinary(UsdaNutritionDataAccess adapter) {
        return adapter.findNutritionWithPortions("  RICE ", Set.of("cup")).orElseThrow();
    }

    private static IngredientNutritionData seasoning(UsdaNutritionDataAccess adapter) {
        return adapter.findSeasoningWithPortions("rice", Set.of("cup")).orElseThrow();
    }

    private static String riceMatches() {
        return foods(food(ORDINARY_ID, "Rice", "Foundation", "Grains", 100),
                food(-1L, "Rice", "SR Legacy", "Grains", 400),
                food(SEASONING_ID, "Rice", "SR Legacy", "Spices and Herbs", 200));
    }

    private static String foods(JSONObject... candidates) {
        return new JSONObject().put("foods", new JSONArray(List.of(candidates))).toString();
    }

    private static JSONObject food(long id, String name, String dataType,
                                   String category, double calories) {
        return new JSONObject().put("fdcId", id).put("description", name)
                .put("dataType", dataType).put("foodCategory", category)
                .put("foodNutrients", new JSONArray()
                        .put(nutrient(1008, "KCAL", calories))
                        .put(nutrient(1003, "G", 10))
                        .put(nutrient(1005, "G", 20))
                        .put(nutrient(1004, "G", 5)));
    }

    private static JSONObject nutrient(int id, String unit, double value) {
        return new JSONObject().put("nutrientId", id).put("unitName", unit).put("value", value);
    }
}
