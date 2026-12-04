package use_case.view_nutrition;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import entity.Ingredient;
import entity.Recipe;
import use_case.view_nutrition.IngredientWeightResolver.PreparedIngredient;
import use_case.view_nutrition.ServingResolver.Resolution;
import use_case.view_nutrition.ViewNutritionOutputData.DataStatus;
import use_case.view_nutrition.ViewNutritionOutputData.IngredientBreakdown;
import use_case.view_nutrition.ViewNutritionOutputData.NutritionValues;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;

/**
 * Calculates available nutrition for a selected recipe.
 */
public class ViewNutritionInteractor implements ViewNutritionInputBoundary {

    private static final int CALORIES = 0;
    private static final int PROTEIN = 1;
    private static final int CARBOHYDRATES = 2;
    private static final int FAT = 3;
    private static final int NUTRIENT_COUNT = 4;

    /** Generic failure feedback for a recipe-wide lookup failure. */
    private static final String LOOKUP_ERROR =
            "Nutrition information could not be retrieved.";
    /** Feedback when the recipe deadline expires before any lookup finishes. */
    private static final String LOOKUP_TIMEOUT =
            "Nutrition lookup timed out. Check your connection and try again.";

    private final NutritionDataAccessInterface nutritionDataAccess;
    private final ViewNutritionOutputBoundary presenter;
    /** Schedules independent ingredient lookups. */
    private final Executor lookupExecutor;
    /** Maximum time to wait for the batch of lookups. */
    private final long lookupTimeoutNanos;
    /** Resolves the serving count and its provenance for each recipe. */
    private final ServingResolver servingResolver;
    /** Prepares measurements and resolves ingredient weights. */
    private final IngredientWeightResolver weightResolver;

    /**
     * Creates a use case with a caller-owned executor and a lookup deadline.
     * @param dataAccess ingredient nutrition source
     * @param output nutrition presentation boundary
     * @param executor ingredient lookup executor
     * @param lookupTimeout maximum time to wait for the batch of lookups
     * @param servings resolves the serving count and its provenance
     * @param weights resolves ingredient weights
     */
    public ViewNutritionInteractor(
            final NutritionDataAccessInterface dataAccess,
            final ViewNutritionOutputBoundary output,
            final Executor executor, final Duration lookupTimeout,
            final ServingResolver servings,
            final IngredientWeightResolver weights) {
        this.nutritionDataAccess = dataAccess;
        this.presenter = output;
        this.lookupExecutor = executor;
        this.lookupTimeoutNanos = lookupTimeout.toNanos();
        this.servingResolver = servings;
        this.weightResolver = weights;
    }

    @Override
    public void execute(ViewNutritionInputData inputData) {
        final long requestId = inputData == null ? 0L : inputData.getRequestId();
        if (inputData == null || inputData.getRecipe() == null) {
            presenter.prepareFailView(requestId,
                    "Select a recipe before viewing nutrition.");
            return;
        }

        try {
            calculateNutrition(requestId, inputData.getRecipe());
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        catch (RuntimeException exception) {
            presenter.prepareFailView(requestId, LOOKUP_ERROR);
        }
    }

    private void calculateNutrition(long requestId, Recipe recipe)
            throws InterruptedException {
        final double[] totals = new double[NUTRIENT_COUNT];
        final boolean[] hasValue = new boolean[NUTRIENT_COUNT];
        final List<IngredientBreakdown> breakdown = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        final List<PreparedIngredient> preparedIngredients = new ArrayList<>();
        final Map<String, PreparedIngredient> lookupIngredients = new LinkedHashMap<>();
        final Map<String, Set<String>> portionRequirements = new LinkedHashMap<>();
        boolean complete = true;
        boolean containsEstimates = false;
        final Resolution servingResolution = servingResolver.resolve(recipe);
        final Integer servings = servingResolution.getServings();
        final Integer knownServings = servingResolution.getKnownServings();
        final ServingProvenance provenance = servingResolution.getProvenance();

        for (Ingredient ingredient : recipe.getIngredients()) {
            final PreparedIngredient prepared = weightResolver.prepare(
                    recipe.getId(), ingredient, knownServings);
            preparedIngredients.add(prepared);
            if (prepared.requiresNutrition()) {
                final String lookupKey = lookupKey(prepared);
                lookupIngredients.putIfAbsent(lookupKey, prepared);
                portionRequirements.computeIfAbsent(lookupKey,
                        ignored -> new HashSet<>());
                if (prepared.needsPortionWeight()) {
                    portionRequirements.get(lookupKey)
                            .add(prepared.getRequestedPortionUnit());
                }
            }
        }

        final Map<String, Future<Optional<IngredientNutritionData>>>
                lookups = lookupNutrition(lookupIngredients,
                        portionRequirements);

        boolean lookupCompleted = false;
        boolean lookupFailed = false;
        boolean lookupTimedOut = false;
        boolean accessDenied = false;
        for (PreparedIngredient originalPrepared : preparedIngredients) {
            Optional<IngredientNutritionData> nutrition = Optional.empty();
            String lookupIssue = null;
            if (originalPrepared.requiresNutrition()) {
                try {
                    nutrition = lookups.get(lookupKey(originalPrepared)).get();
                    lookupCompleted = true;
                } catch (ExecutionException exception) {
                    lookupFailed = true;
                    if (exception.getCause() instanceof NutritionAccessException) {
                        accessDenied = true;
                        lookupIssue = NutritionAccessException.MESSAGE;
                    } else {
                        lookupIssue = "Nutrition lookup failed.";
                    }
                } catch (CancellationException exception) {
                    lookupFailed = true;
                    lookupTimedOut = true;
                    lookupIssue = "Nutrition lookup timed out.";
                }
            }

            final IngredientResult result = lookupIssue == null
                    ? calculateIngredient(weightResolver.resolvePortionWeight(
                            originalPrepared, nutrition), nutrition)
                    : unavailableIngredient(originalPrepared.getIngredient(),
                            originalPrepared.getNormalizedUnit(), null,
                            originalPrepared.isEstimatedWeight());
            if (nutrition.isPresent()
                    && nutrition.get().isPortionLookupFailed()) {
                lookupIssue = nutrition.get().getPortionLookupIssue();
            }
            final IngredientBreakdown row = lookupIssue == null
                    ? result.breakdown
                    : result.breakdown.withTemporaryIssue(lookupIssue);
            breakdown.add(row);
            containsEstimates = containsEstimates || result.containsEstimate;
            complete = complete && result.complete;
            if (row.getNote() != null) {
                notes.add(row.getNote());
            }
            if (lookupIssue != null) {
                notes.add(row.getIngredientName() + ": " + lookupIssue);
            }

            addKnownValue(totals, hasValue, CALORIES,
                    row.getContribution().getCaloriesKcal());
            addKnownValue(totals, hasValue, PROTEIN,
                    row.getContribution().getProteinG());
            addKnownValue(totals, hasValue, CARBOHYDRATES,
                    row.getContribution().getCarbohydratesG());
            addKnownValue(totals, hasValue, FAT,
                    row.getContribution().getFatG());
        }
        if (lookupFailed && !lookupCompleted) {
            presenter.prepareFailView(requestId, accessDenied
                    ? NutritionAccessException.MESSAGE
                    : lookupTimedOut ? LOOKUP_TIMEOUT : LOOKUP_ERROR);
            return;
        }

        final NutritionValues totalNutrition = createNutritionValues(totals, hasValue);
        final boolean hasUsableData = totalNutrition.hasAnyValue();
        complete = complete && hasUsableData;

        final boolean validServings = servingResolution.hasValidServings();
        final boolean perServingAvailable = validServings && hasUsableData;
        final NutritionValues perServingNutrition = perServingAvailable
                ? divideNutrition(totalNutrition, servings)
                : unavailableNutrition();

        if (!validServings) {
            notes.add("Per-serving nutrition is unavailable because the serving count is unknown.");
        }
        else if (provenance == ServingProvenance.ESTIMATED) {
            notes.add("Serving count was estimated from an explicit recipe instruction.");
        }
        else if (provenance == ServingProvenance.DEFAULTED) {
            notes.add("TheMealDB has no serving count. Assuming " + servings + " servings.");
        }
        if (!hasUsableData) {
            notes.add("No usable nutrition data is available for this recipe.");
        }
        else if (!complete) {
            notes.add("Totals include only available ingredient nutrition and are incomplete.");
        }

        final ViewNutritionOutputData outputData = new ViewNutritionOutputData(
                requestId, recipe.getId(), recipe.getName(), servings,
                provenance, totalNutrition, perServingNutrition,
                breakdown, notes, complete,
                perServingAvailable, containsEstimates);
        presenter.prepareSuccessView(outputData);
    }

    private Map<String, Future<Optional<IngredientNutritionData>>>
            lookupNutrition(final Map<String, PreparedIngredient> ingredients,
                            final Map<String, Set<String>> portionRequirements)
            throws InterruptedException {
        final ExecutorCompletionService<Optional<IngredientNutritionData>>
                completions = new ExecutorCompletionService<>(lookupExecutor);
        final Map<String, Future<Optional<IngredientNutritionData>>> lookups =
                new LinkedHashMap<>();
        try {
            for (Map.Entry<String, PreparedIngredient> entry
                    : ingredients.entrySet()) {
                if (Thread.interrupted()) {
                    throw new InterruptedException();
                }
                final String key = entry.getKey();
                final PreparedIngredient prepared = entry.getValue();
                final Set<String> requestedPortions =
                        portionRequirements.get(key);
                lookups.put(key, completions.submit(
                        () -> findNutrition(prepared, requestedPortions)));
            }
            final long waitStarted = System.nanoTime();
            for (int remaining = lookups.size(); remaining > 0; remaining--) {
                final long timeLeft = lookupTimeoutNanos
                        - (System.nanoTime() - waitStarted);
                if (completions.poll(timeLeft, TimeUnit.NANOSECONDS) == null) {
                    // Let started work fill the cache for the next request.
                    lookups.values().forEach(lookup -> lookup.cancel(false));
                    break;
                }
            }
            return lookups;
        } catch (InterruptedException | RuntimeException exception) {
            // Running lookups can still fill the cache for a newer recipe.
            lookups.values().forEach(lookup -> lookup.cancel(false));
            throw exception;
        }
    }

    private Optional<IngredientNutritionData> findNutrition(
            final PreparedIngredient prepared,
            final Set<String> requestedPortions) {
        return prepared.requiresSeasoning() && !requestedPortions.isEmpty()
                ? nutritionDataAccess.findSeasoningWithPortions(
                        prepared.getLookupName(), requestedPortions)
                : !requestedPortions.isEmpty()
                ? nutritionDataAccess.findNutritionWithPortions(
                        prepared.getLookupName(), requestedPortions)
                : nutritionDataAccess.findNutrition(prepared.getLookupName());
    }

    private String lookupKey(PreparedIngredient ingredient) {
        final String name = Ingredient.foodNameKey(ingredient.getLookupName());
        return ingredient.requiresSeasoning() ? "\u0000" + name : name;
    }

    private IngredientResult calculateIngredient(
            PreparedIngredient prepared,
            Optional<IngredientNutritionData> nutritionResult) {
        final Ingredient ingredient = prepared.getIngredient();
        final String normalizedUnit = prepared.getNormalizedUnit();
        final Double weightInGrams = prepared.getWeightInGrams();
        final boolean estimatedWeight = prepared.isEstimatedWeight();

        if (nutritionResult.isEmpty() && prepared.requiresNutrition()) {
            return unavailableIngredient(ingredient, normalizedUnit,
                    "No matching food was found for " + ingredient.getName()
                            + ".",
                    estimatedWeight);
        }

        if (weightInGrams == null) {
            final String note = prepared.needsPortionWeight()
                    && !Ingredient.isPackageUnit(normalizedUnit)
                    ? "No documented weight is available for "
                            + ingredient.getName() + "."
                    : prepared.missingWeightNote();
            return unavailableIngredient(
                    ingredient, normalizedUnit, note, false);
        }

        final IngredientNutritionData nutrition = nutritionResult.orElseThrow();
        final double scale = weightInGrams / 100.0;
        final NutritionValues contribution = new NutritionValues(
                scale(nutrition.getCaloriesKcalPer100g(), scale),
                scale(nutrition.getProteinGPer100g(), scale),
                scale(nutrition.getCarbohydratesGPer100g(), scale),
                scale(nutrition.getFatGPer100g(), scale));
        final boolean allNutrientsKnown = allNutrientsKnown(contribution);
        final boolean estimatedNutrition = nutrition.isEstimatedNutritionData();
        final boolean containsEstimate = estimatedWeight || estimatedNutrition;

        final DataStatus status;
        if (!allNutrientsKnown) {
            status = DataStatus.NOT_AVAILABLE;
        }
        else if (containsEstimate) {
            status = DataStatus.ESTIMATED;
        }
        else {
            status = DataStatus.AVAILABLE;
        }

        String note = createEstimateNote(ingredient.getName(), estimatedWeight,
                estimatedNutrition, nutrition.getNote(),
                prepared.isAssumedPortionResolved());
        if (!allNutrientsKnown) {
            note = "Some nutrient values are unavailable for " + ingredient.getName() + ".";
        }

        final IngredientBreakdown row = new IngredientBreakdown(
                ingredient.getName(), ingredient.getQuantity(), normalizedUnit,
                contribution, status, estimatedWeight, estimatedNutrition, note);
        return new IngredientResult(row, allNutrientsKnown,
                containsEstimate && contribution.hasAnyValue());
    }

    private IngredientResult unavailableIngredient(Ingredient ingredient,
                                                   String normalizedUnit, String note,
                                                   boolean estimatedWeight) {
        final IngredientBreakdown row = new IngredientBreakdown(
                ingredient.getName(), ingredient.getQuantity(), normalizedUnit,
                unavailableNutrition(), DataStatus.NOT_AVAILABLE,
                estimatedWeight, false, note);
        return new IngredientResult(row, false, false);
    }

    private String createEstimateNote(String ingredientName, boolean estimatedWeight,
                                      boolean estimatedNutrition, String dataNote,
                                      boolean assumedPortionResolved) {
        String estimateNote = null;
        if (estimatedWeight && estimatedNutrition) {
            estimateNote = ingredientName
                    + " uses an estimated weight and estimated nutrition data.";
        }
        else if (assumedPortionResolved) {
            estimateNote = ingredientName
                    + " uses a documented typical portion weight.";
        }
        else if (estimatedWeight) {
            estimateNote = ingredientName
                    + " uses a documented food-category average weight.";
        }
        else if (estimatedNutrition) {
            estimateNote = ingredientName + " uses estimated nutrition data.";
        }

        if (estimateNote == null) {
            return dataNote;
        }
        if (dataNote == null) {
            return estimateNote;
        }
        return estimateNote + " " + dataNote;
    }

    private Double scale(Double nutrientPer100g, double factor) {
        return nutrientPer100g == null ? null : nutrientPer100g * factor;
    }

    private boolean allNutrientsKnown(NutritionValues values) {
        return values.getCaloriesKcal() != null && values.getProteinG() != null
                && values.getCarbohydratesG() != null && values.getFatG() != null;
    }

    private void addKnownValue(double[] totals, boolean[] hasValue,
                               int nutrientIndex, Double value) {
        if (value != null) {
            totals[nutrientIndex] += value;
            hasValue[nutrientIndex] = true;
        }
    }

    private NutritionValues createNutritionValues(double[] totals, boolean[] hasValue) {
        return new NutritionValues(
                hasValue[CALORIES] ? totals[CALORIES] : null,
                hasValue[PROTEIN] ? totals[PROTEIN] : null,
                hasValue[CARBOHYDRATES] ? totals[CARBOHYDRATES] : null,
                hasValue[FAT] ? totals[FAT] : null);
    }

    private NutritionValues divideNutrition(NutritionValues values, int servings) {
        return new NutritionValues(
                divide(values.getCaloriesKcal(), servings),
                divide(values.getProteinG(), servings),
                divide(values.getCarbohydratesG(), servings),
                divide(values.getFatG(), servings));
    }

    private Double divide(Double value, int servings) {
        return value == null ? null : value / servings;
    }

    private NutritionValues unavailableNutrition() {
        return new NutritionValues(null, null, null, null);
    }

    /** Keeps the calculation result for one pass through the ingredient loop. */
    private static class IngredientResult {
        private final IngredientBreakdown breakdown;
        private final boolean complete;
        private final boolean containsEstimate;

        IngredientResult(IngredientBreakdown breakdown, boolean complete,
                         boolean containsEstimate) {
            this.breakdown = breakdown;
            this.complete = complete;
            this.containsEstimate = containsEstimate;
        }
    }
}
