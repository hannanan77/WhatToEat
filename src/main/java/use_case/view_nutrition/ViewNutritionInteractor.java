package use_case.view_nutrition;

import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.OnlineRecipe;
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
    private static final int MAX_SERVINGS = 50;
    private static final int DEFAULT_IMPORTED_SERVINGS = 4;
    private static final int MAX_CONCURRENT_LOOKUPS = 3;
    private static final int RECIPE_LOOKUP_TIMEOUT_SECONDS = 25;
    // Mississippi State University Extension defines a pinch as 1/16 teaspoon.
    // A splash has no fixed standard. Use one teaspoon when a weight is supported.
    private static final Map<String, Double> DEFAULT_TEASPOONS = Map.of(
            "to taste", 1.0 / 16.0, "pinch", 1.0 / 16.0,
            "dash", 1.0 / 8.0, "splash", 1.0);
    private static final Set<String> SPOON_UNITS = Set.of("tsp", "tbsp");
    private static final double VOLUME_DENSITY_TOLERANCE = 0.02;
    private static final AtomicInteger LOOKUP_THREAD_SEQUENCE = new AtomicInteger();
    private static final ExecutorService LOOKUP_EXECUTOR =
            Executors.newFixedThreadPool(MAX_CONCURRENT_LOOKUPS, task -> {
                final Thread thread = new Thread(task,
                        "nutrition-lookup-" + LOOKUP_THREAD_SEQUENCE.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            });
    private static final Pattern SERVES_PATTERN = Pattern.compile(
            "(?i)\\bserves\\s*:?\\s*(\\d{1,2})\\b");
    private static final Pattern MAKES_PATTERN = Pattern.compile(
            "(?i)\\bmakes\\s+(\\d{1,2})\\s+(?:servings?|portions?)\\b");
    private static final Pattern YIELD_PATTERN = Pattern.compile(
            "(?i)\\byield\\s*:?\\s*(\\d{1,2})"
                    + "\\s+(?:servings?|portions?)\\b");
    private static final Pattern DIVIDE_PATTERN = Pattern.compile(
            "(?i)\\bdivide\\s+(?:between|among)\\s+(\\d{1,2})\\s+(?:bowls|plates)\\b");
    private static final List<Pattern> SERVING_PATTERNS = List.of(
            SERVES_PATTERN, MAKES_PATTERN, YIELD_PATTERN, DIVIDE_PATTERN);

    private final NutritionDataAccessInterface nutritionDataAccess;
    private final ViewNutritionOutputBoundary presenter;

    public ViewNutritionInteractor(NutritionDataAccessInterface nutritionDataAccess,
                                   ViewNutritionOutputBoundary presenter) {
        this.nutritionDataAccess = nutritionDataAccess;
        this.presenter = presenter;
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
        catch (TimeoutException exception) {
            presenter.prepareFailView(requestId,
                    "Nutrition lookup timed out. Check your connection and try again.");
        }
        catch (ExecutionException | RuntimeException exception) {
            presenter.prepareFailView(requestId,
                    "Nutrition information could not be retrieved.");
        }
    }

    private void calculateNutrition(long requestId, Recipe recipe)
            throws InterruptedException, ExecutionException, TimeoutException {
        final double[] totals = new double[NUTRIENT_COUNT];
        final boolean[] hasValue = new boolean[NUTRIENT_COUNT];
        final List<IngredientBreakdown> breakdown = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        final List<PreparedIngredient> preparedIngredients = new ArrayList<>();
        final Map<String, CompletableFuture<Optional<IngredientNutritionData>>> lookups =
                new LinkedHashMap<>();
        final Map<String, PreparedIngredient> lookupIngredients = new LinkedHashMap<>();
        final Map<String, Set<String>> portionRequirements = new LinkedHashMap<>();
        boolean complete = true;
        boolean containsEstimates = false;
        final ServingResolution servingResolution = resolveServings(recipe);
        final Integer servings = servingResolution.servings;
        final Integer knownServings = servingResolution.provenance == ServingProvenance.DEFAULTED
                ? null : servings;

        for (Ingredient ingredient : recipe.getIngredients()) {
            final PreparedIngredient prepared = prepareRecipeIngredient(
                    recipe.getId(), ingredient, knownServings);
            preparedIngredients.add(prepared);
            if (prepared.weightInGrams != null || prepared.needsPortionWeight()) {
                final String lookupKey = lookupKey(prepared);
                lookupIngredients.putIfAbsent(lookupKey, prepared);
                portionRequirements.computeIfAbsent(lookupKey,
                        ignored -> new HashSet<>());
                if (prepared.needsPortionWeight()) {
                    portionRequirements.get(lookupKey).add(prepared.requestedPortionUnit);
                }
            }
        }

        for (Map.Entry<String, PreparedIngredient> lookup : lookupIngredients.entrySet()) {
            final PreparedIngredient prepared = lookup.getValue();
            final Set<String> requestedPortions =
                    portionRequirements.get(lookup.getKey());
            lookups.put(lookup.getKey(), CompletableFuture.supplyAsync(
                    () -> requiresSeasoning(prepared) && !requestedPortions.isEmpty()
                            ? nutritionDataAccess.findSeasoningWithPortions(
                                    prepared.lookupName, requestedPortions)
                            : !requestedPortions.isEmpty()
                            ? nutritionDataAccess.findNutritionWithPortions(
                                    prepared.lookupName, requestedPortions)
                            : nutritionDataAccess.findNutrition(prepared.lookupName),
                    LOOKUP_EXECUTOR));
        }

        final CompletableFuture<Void> finished = CompletableFuture.allOf(
                lookups.values().toArray(new CompletableFuture<?>[0]));
        for (CompletableFuture<?> lookup : lookups.values()) {
            lookup.whenComplete((result, failure) -> {
                if (failure != null) {
                    finished.completeExceptionally(failure);
                }
            });
        }
        try {
            finished.get(RECIPE_LOOKUP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
        catch (InterruptedException | ExecutionException | TimeoutException exception) {
            lookups.values().forEach(lookup -> lookup.cancel(false));
            throw exception;
        }

        for (PreparedIngredient originalPrepared : preparedIngredients) {
            final Optional<IngredientNutritionData> nutrition =
                    originalPrepared.weightInGrams == null
                            && !originalPrepared.needsPortionWeight()
                            ? Optional.empty()
                            : lookups.get(lookupKey(originalPrepared)).join();
            final PreparedIngredient prepared = resolvePortionWeight(
                    originalPrepared, nutrition);
            final IngredientResult result = calculateIngredient(prepared, nutrition);
            breakdown.add(result.breakdown);
            containsEstimates = containsEstimates || result.containsEstimate;

            if (!result.complete) {
                complete = false;
                notes.add(result.breakdown.getNote());
            }
            else if (result.breakdown.getNote() != null) {
                notes.add(result.breakdown.getNote());
            }

            addKnownValue(totals, hasValue, CALORIES,
                    result.breakdown.getContribution().getCaloriesKcal());
            addKnownValue(totals, hasValue, PROTEIN,
                    result.breakdown.getContribution().getProteinG());
            addKnownValue(totals, hasValue, CARBOHYDRATES,
                    result.breakdown.getContribution().getCarbohydratesG());
            addKnownValue(totals, hasValue, FAT,
                    result.breakdown.getContribution().getFatG());
        }

        final NutritionValues totalNutrition = createNutritionValues(totals, hasValue);
        final boolean hasUsableData = totalNutrition.hasAnyValue();
        complete = complete && hasUsableData;

        final boolean validServings = servings != null && servings > 0;
        final boolean perServingAvailable = validServings && hasUsableData;
        final NutritionValues perServingNutrition = perServingAvailable
                ? divideNutrition(totalNutrition, servings)
                : unavailableNutrition();

        if (!validServings) {
            notes.add("Per-serving nutrition is unavailable because the serving count is unknown.");
        }
        else if (servingResolution.provenance == ServingProvenance.ESTIMATED) {
            notes.add("Serving count was estimated from an explicit recipe instruction.");
        }
        else if (servingResolution.provenance == ServingProvenance.DEFAULTED) {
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
                servingResolution.provenance, totalNutrition, perServingNutrition,
                breakdown, notes, complete,
                perServingAvailable, containsEstimates);
        presenter.prepareSuccessView(outputData);
    }

    private ServingResolution resolveServings(Recipe recipe) {
        if (recipe.getServings() != null) {
            return new ServingResolution(recipe.getServings(), ServingProvenance.GIVEN);
        }

        final Set<Integer> instructionCounts = new HashSet<>();
        for (String instruction : recipe.getInstructions()) {
            for (Pattern pattern : SERVING_PATTERNS) {
                final Matcher matcher = pattern.matcher(instruction);
                while (matcher.find()) {
                    final int count = Integer.parseInt(matcher.group(1));
                    if (count >= 1 && count <= MAX_SERVINGS
                            && !startsServingRange(instruction, matcher.end(1))) {
                        instructionCounts.add(count);
                    }
                }
            }
        }

        if (instructionCounts.size() == 1) {
            return new ServingResolution(instructionCounts.iterator().next(),
                    ServingProvenance.ESTIMATED);
        }
        if (OnlineRecipe.isImportedRecipeId(recipe.getId())) {
            return new ServingResolution(DEFAULT_IMPORTED_SERVINGS, ServingProvenance.DEFAULTED);
        }
        return new ServingResolution(null, ServingProvenance.UNKNOWN);
    }

    private boolean startsServingRange(String instruction, int countEndIndex) {
        final String remainder = instruction.substring(countEndIndex).trim();
        return remainder.matches("^(?:-|–|—|to)\\s*\\d+.*");
    }

    private PreparedIngredient prepareRecipeIngredient(String recipeId, Ingredient original,
                                                         Integer knownServings) {
        final Ingredient measured = original.recoverSavedMixedMeasure();
        return nutritionDataAccess.findRecipePortion(recipeId, measured, knownServings)
                .map(portion -> new PreparedIngredient(
                        new Ingredient(original.getName(), portion.getQuantity(), "g"), "g",
                        portion.getQuantity(), true, portion.getName(), null, true))
                .orElseGet(() -> prepareIngredient(measured));
    }

    private PreparedIngredient prepareIngredient(Ingredient ingredient) {
        String normalizedUnit = ingredient.getNormalizedUnit();
        final CountInterpretation countInterpretation =
                interpretImplicitCount(ingredient, normalizedUnit);
        final String lookupName = countInterpretation == null
                ? ingredient.getName() : countInterpretation.foodName;
        final Double weightInGrams = ingredient.getWeightInGrams();
        if (countInterpretation != null) {
            normalizedUnit = countInterpretation.requestedUnit;
        }
        final String requestedPortionUnit = requestedPortionUnit(ingredient, normalizedUnit);
        return new PreparedIngredient(ingredient, normalizedUnit,
                weightInGrams, false, lookupName, requestedPortionUnit, false);
    }

    private PreparedIngredient resolvePortionWeight(
            PreparedIngredient prepared,
            Optional<IngredientNutritionData> nutritionResult) {
        if (!prepared.needsPortionWeight() || nutritionResult.isEmpty()) {
            return prepared;
        }

        final IngredientNutritionData nutrition = nutritionResult.get();
        final String conversionUnit = prepared.requestedPortionUnit;
        final Double defaultTeaspoons = DEFAULT_TEASPOONS.get(measurementKey(prepared.normalizedUnit));
        if (requiresSeasoning(prepared) && !nutrition.isSeasoning()) {
            return prepared;
        }

        final double quantity = defaultTeaspoons == null ? prepared.ingredient.getQuantity()
                : defaultTeaspoons * (prepared.ingredient.hasKnownQuantity()
                        ? prepared.ingredient.getQuantity() : 1.0);
        final Optional<Double> gramsPerPortion = nutrition.getPortionWeightG(conversionUnit);
        Double totalWeight = gramsPerPortion.map(grams -> quantity * grams).orElse(null);
        final Double millilitres = Ingredient.millilitresPerUnit(conversionUnit);
        if (totalWeight == null && millilitres != null) {
            totalWeight = documentedVolumeWeight(nutrition, conversionUnit, quantity * millilitres);
        }
        if (totalWeight == null) {
            totalWeight = referenceWeight(prepared.lookupName, quantity, conversionUnit).orElse(null);
        }
        final Double density = nutrition.getCategoryDensityGPerMl();
        final boolean categoryEstimate = totalWeight == null
                && density != null && millilitres != null;
        if (categoryEstimate) {
            totalWeight = quantity * millilitres * density;
        }
        if (!isValidWeight(totalWeight)) {
            return prepared;
        }
        final boolean assumedPortion = defaultTeaspoons != null
                || Ingredient.isCountUnit(conversionUnit) || Ingredient.isPackageUnit(conversionUnit);
        return new PreparedIngredient(prepared.ingredient, prepared.normalizedUnit,
                totalWeight, assumedPortion || categoryEstimate, prepared.lookupName,
                prepared.requestedPortionUnit, assumedPortion);
    }

    private Double documentedVolumeWeight(IngredientNutritionData nutrition, String unit, double volume) {
        final Map<String, Double> portions = nutrition.getPortionWeightsG();
        final boolean preferSpoons = SPOON_UNITS.contains(unit)
                && portions.keySet().stream().anyMatch(SPOON_UNITS::contains);
        final DoubleSummaryStatistics densities = portions.entrySet().stream()
                .filter(entry -> Ingredient.millilitresPerUnit(entry.getKey()) != null
                        && (!preferSpoons || SPOON_UNITS.contains(entry.getKey())))
                .mapToDouble(entry -> entry.getValue() / Ingredient.millilitresPerUnit(entry.getKey()))
                .summaryStatistics();
        return densities.getCount() > 0
                && densities.getMax() <= densities.getMin() * (1.0 + VOLUME_DENSITY_TOLERANCE)
                ? densities.getAverage() * volume : null;
    }

    private Optional<Double> referenceWeight(String ingredientName,
                                             double quantity, String unit) {
        final Ingredient normalizedIngredient = new Ingredient(
                ingredientName, quantity, unit);
        return nutritionDataAccess.estimateWeightInGrams(normalizedIngredient)
                .filter(this::isValidWeight);
    }

    private String requestedPortionUnit(Ingredient ingredient,
                                        String normalizedUnit) {
        if (DEFAULT_TEASPOONS.containsKey(measurementKey(normalizedUnit))) {
            return "tsp";
        }
        if (ingredient.hasKnownQuantity() && (Ingredient.millilitresPerUnit(normalizedUnit) != null
                || Ingredient.isCountUnit(normalizedUnit)
                || Ingredient.isPackageUnit(normalizedUnit))) {
            return normalizedUnit;
        }
        return null;
    }

    private String measurementKey(String unit) {
        return unit.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replaceFirst("^a ", "");
    }

    private boolean requiresSeasoning(PreparedIngredient ingredient) {
        final String unit = measurementKey(ingredient.normalizedUnit);
        return DEFAULT_TEASPOONS.containsKey(unit) && !"splash".equals(unit);
    }

    private String lookupKey(PreparedIngredient ingredient) {
        final String name = Ingredient.foodNameKey(ingredient.lookupName);
        return requiresSeasoning(ingredient) ? "\u0000" + name : name;
    }

    private CountInterpretation interpretImplicitCount(Ingredient ingredient,
                                                        String normalizedUnit) {
        if (!ingredient.hasKnownQuantity()
                || !("unspecified".equalsIgnoreCase(normalizedUnit)
                || "pc".equals(normalizedUnit))) {
            return null;
        }

        final String name = ingredient.getName().trim();
        final int finalSpace = name.lastIndexOf(' ');
        if (finalSpace < 1) {
            return new CountInterpretation(name, "pc");
        }
        final String finalWord = name.substring(finalSpace + 1)
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        final String countUnit = Ingredient.normalizeUnitToken(finalWord);
        if ("pc".equals(countUnit)
                || (!Ingredient.isCountUnit(countUnit) && !Ingredient.isPackageUnit(countUnit))) {
            return new CountInterpretation(name, "pc");
        }
        final String foodName = name.substring(0, finalSpace).trim();
        return new CountInterpretation(foodName, countUnit);
    }

    private IngredientResult calculateIngredient(
            PreparedIngredient prepared,
            Optional<IngredientNutritionData> nutritionResult) {
        final Ingredient ingredient = prepared.ingredient;
        final String normalizedUnit = prepared.normalizedUnit;
        final Double weightInGrams = prepared.weightInGrams;
        final boolean estimatedWeight = prepared.estimatedWeight;

        if (nutritionResult.isEmpty() && (weightInGrams != null || prepared.needsPortionWeight())) {
            return unavailableIngredient(ingredient, normalizedUnit,
                    "Nutrition data is unavailable for " + ingredient.getName() + ".",
                    estimatedWeight);
        }

        if (weightInGrams == null) {
            if (Ingredient.isPackageUnit(normalizedUnit) && ingredient.hasKnownQuantity()) {
                return unavailableIngredient(ingredient, normalizedUnit,
                        "No documented " + normalizedUnit + " weight for " + ingredient.getName() + ".",
                        false);
            }
            final String note = ingredient.hasKnownQuantity()
                    ? ingredient.getName() + " uses an unsupported weight unit."
                    : ingredient.getName() + " has an unknown quantity.";
            return unavailableIngredient(ingredient, normalizedUnit, note, false);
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
                prepared.assumedPortionResolved);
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

    private boolean isValidWeight(Double weight) {
        return weight != null && Double.isFinite(weight) && weight > 0.0;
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

    private static class PreparedIngredient {
        private final Ingredient ingredient;
        private final String normalizedUnit;
        private final Double weightInGrams;
        private final boolean estimatedWeight;
        private final String lookupName;
        private final String requestedPortionUnit;
        private final boolean assumedPortionResolved;

        PreparedIngredient(Ingredient ingredient, String normalizedUnit,
                           Double weightInGrams, boolean estimatedWeight,
                           String lookupName, String requestedPortionUnit,
                           boolean assumedPortionResolved) {
            this.ingredient = ingredient;
            this.normalizedUnit = normalizedUnit;
            this.weightInGrams = weightInGrams;
            this.estimatedWeight = estimatedWeight;
            this.lookupName = lookupName;
            this.requestedPortionUnit = requestedPortionUnit;
            this.assumedPortionResolved = assumedPortionResolved;
        }

        private boolean needsPortionWeight() {
            return weightInGrams == null && requestedPortionUnit != null;
        }
    }

    private static class CountInterpretation {
        private final String foodName;
        private final String requestedUnit;

        CountInterpretation(String foodName, String requestedUnit) {
            this.foodName = foodName;
            this.requestedUnit = requestedUnit;
        }
    }

    private static class ServingResolution {
        private final Integer servings;
        private final ServingProvenance provenance;

        ServingResolution(Integer servings, ServingProvenance provenance) {
            this.servings = servings;
            this.provenance = provenance;
        }
    }
}
