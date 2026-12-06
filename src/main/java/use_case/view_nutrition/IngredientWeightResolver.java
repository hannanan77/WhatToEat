package use_case.view_nutrition;

import entity.Ingredient;
import java.util.DoubleSummaryStatistics;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Resolves ingredient measurements into grams for Nutrition calculations. */
public final class IngredientWeightResolver {

    /**
     * Mississippi State University Extension defines a pinch as 1/16 teaspoon.
     * A splash has no fixed standard. Use a teaspoon when weight is supported.
     */
    private static final Map<String, Double> DEFAULT_TEASPOONS = Map.of(
            "to taste", 1.0 / 16.0, "pinch", 1.0 / 16.0,
            "dash", 1.0 / 8.0, "splash", 1.0);
    /** Spoon measurements preferred when resolving another spoon unit. */
    private static final Set<String> SPOON_UNITS = Set.of("tsp", "tbsp");
    /** Maximum relative difference between documented volume densities. */
    private static final double VOLUME_DENSITY_TOLERANCE = 0.02;

    /** Supplies recipe-specific and general reference weights. */
    private final IngredientWeightLookup weightLookup;

    /**
     * Creates a resolver for the supplied source of nutrition references.
     *
     * @param dataAccess provides reference weights
     */
    public IngredientWeightResolver(
            final IngredientWeightLookup dataAccess) {
        this.weightLookup = dataAccess;
    }

    /**
     * Prepares the measurement and portion requirements before lookup.
     *
     * @param recipeId identifies the recipe for recipe-specific references
     * @param original ingredient before measurement normalization
     * @param knownServings explicit or inferred count, or null if unknown
     * @return the prepared measurement and lookup requirements
     */
    PreparedIngredient prepare(
            final String recipeId, final Ingredient original,
            final Integer knownServings) {
        final Ingredient measured = original.recoverSavedMixedMeasure();
        return weightLookup.findRecipePortion(
                        recipeId, measured, knownServings)
                .map(portion -> new PreparedIngredient(
                        new Ingredient(original.getName(),
                                portion.getQuantity(), "g"), "g",
                        portion.getQuantity(), true, portion.getName(),
                        null, true))
                .orElseGet(() -> prepareIngredient(measured));
    }

    private PreparedIngredient prepareIngredient(
            final Ingredient ingredient) {
        String normalizedUnit = ingredient.getNormalizedUnit();
        final CountInterpretation countInterpretation =
                interpretImplicitCount(ingredient, normalizedUnit);
        final String lookupName = countInterpretation == null
                ? ingredient.getName() : countInterpretation.foodName;
        final Double weightInGrams = ingredient.getWeightInGrams();
        if (countInterpretation != null) {
            normalizedUnit = countInterpretation.requestedUnit;
        }
        final String requestedPortionUnit =
                requestedPortionUnit(ingredient, normalizedUnit);
        return new PreparedIngredient(ingredient, normalizedUnit,
                weightInGrams, false, lookupName, requestedPortionUnit, false);
    }

    /**
     * Resolves a requested portion using the selected food and references.
     *
     * @param prepared measurement and requested portion
     * @param nutritionResult data for the selected food, if available
     * @return the resolved measurement, or the original if unresolved
     */
    PreparedIngredient resolvePortionWeight(
            final PreparedIngredient prepared,
            final Optional<IngredientNutritionData> nutritionResult) {
        if (!prepared.needsPortionWeight() || nutritionResult.isEmpty()) {
            return prepared;
        }

        final IngredientNutritionData nutrition = nutritionResult.get();
        final String conversionUnit = prepared.requestedPortionUnit;
        final Double defaultTeaspoons =
                DEFAULT_TEASPOONS.get(measurementKey(prepared.normalizedUnit));
        if (prepared.requiresSeasoning() && !nutrition.isSeasoning()) {
            return prepared;
        }

        final double quantity = defaultTeaspoons == null
                ? prepared.ingredient.getQuantity()
                : defaultTeaspoons * (prepared.ingredient.hasKnownQuantity()
                ? prepared.ingredient.getQuantity() : 1.0);
        final Optional<Double> gramsPerPortion =
                nutrition.getPortionWeightG(conversionUnit);
        Double totalWeight =
                gramsPerPortion.map(grams -> quantity * grams).orElse(null);
        final Double millilitres =
                Ingredient.millilitresPerUnit(conversionUnit);
        if (totalWeight == null && millilitres != null) {
            totalWeight = documentedVolumeWeight(
                    nutrition, conversionUnit, quantity * millilitres);
        }
        if (totalWeight == null) {
            totalWeight = referenceWeight(prepared.lookupName, quantity,
                    conversionUnit, nutrition.getSelectedFoodIdentity())
                    .orElse(null);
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
                || Ingredient.isCountUnit(conversionUnit)
                || Ingredient.isPackageUnit(conversionUnit);
        return new PreparedIngredient(
                prepared.ingredient, prepared.normalizedUnit, totalWeight,
                assumedPortion || categoryEstimate, prepared.lookupName,
                prepared.requestedPortionUnit, assumedPortion);
    }

    private Double documentedVolumeWeight(
            final IngredientNutritionData nutrition, final String unit,
            final double volume) {
        final Map<String, Double> portions = nutrition.getPortionWeightsG();
        final boolean preferSpoons = SPOON_UNITS.contains(unit)
                && portions.keySet().stream().anyMatch(SPOON_UNITS::contains);
        final DoubleSummaryStatistics densities = portions.entrySet().stream()
                .filter(entry ->
                        Ingredient.millilitresPerUnit(entry.getKey()) != null
                                && (!preferSpoons
                                || SPOON_UNITS.contains(entry.getKey())))
                .mapToDouble(entry -> entry.getValue()
                        / Ingredient.millilitresPerUnit(entry.getKey()))
                .summaryStatistics();
        return densities.getCount() > 0
                && densities.getMax()
                <= densities.getMin() * (1.0 + VOLUME_DENSITY_TOLERANCE)
                ? densities.getAverage() * volume : null;
    }

    private Optional<Double> referenceWeight(
            final String ingredientName, final double quantity,
            final String unit, final Optional<String> selectedFoodIdentity) {
        final Ingredient normalizedIngredient = new Ingredient(
                ingredientName, quantity, unit);
        return weightLookup.estimateWeightInGrams(
                        normalizedIngredient, selectedFoodIdentity)
                .filter(this::isValidWeight);
    }

    private String requestedPortionUnit(
            final Ingredient ingredient, final String normalizedUnit) {
        if (DEFAULT_TEASPOONS.containsKey(measurementKey(normalizedUnit))) {
            return "tsp";
        }
        if (ingredient.hasKnownQuantity()
                && (Ingredient.millilitresPerUnit(normalizedUnit) != null
                || Ingredient.isCountUnit(normalizedUnit)
                || Ingredient.isPackageUnit(normalizedUnit))) {
            return normalizedUnit;
        }
        return null;
    }

    private static String measurementKey(final String unit) {
        return unit.toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ").replaceFirst("^a ", "");
    }

    private CountInterpretation interpretImplicitCount(
            final Ingredient ingredient, final String normalizedUnit) {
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
                || (!Ingredient.isCountUnit(countUnit)
                && !Ingredient.isPackageUnit(countUnit))) {
            return new CountInterpretation(name, "pc");
        }
        final String foodName = name.substring(0, finalSpace).trim();
        return new CountInterpretation(foodName, countUnit);
    }

    private boolean isValidWeight(final Double weight) {
        return weight != null && Double.isFinite(weight) && weight > 0.0;
    }

    /** Carries the measurement, lookup requirements and weight provenance. */
    static final class PreparedIngredient {
        /** Ingredient with its recovered or recipe-specific amount. */
        private final Ingredient ingredient;
        /** Canonical measurement unit for display. */
        private final String normalizedUnit;
        /** Resolved grams, or null when unresolved. */
        private final Double weightInGrams;
        /** Whether the resolved weight is estimated. */
        private final boolean estimatedWeight;
        /** Food name used for nutrition and reference lookups. */
        private final String lookupName;
        /** Portion to request from the selected food, or null. */
        private final String requestedPortionUnit;
        /** Whether the estimate used a typical portion. */
        private final boolean assumedPortionResolved;

        private PreparedIngredient(
                final Ingredient item, final String unit,
                final Double grams, final boolean estimated, final String food,
                final String requestedUnit, final boolean assumedPortion) {
            this.ingredient = item;
            this.normalizedUnit = unit;
            this.weightInGrams = grams;
            this.estimatedWeight = estimated;
            this.lookupName = food;
            this.requestedPortionUnit = requestedUnit;
            this.assumedPortionResolved = assumedPortion;
        }

        Ingredient getIngredient() {
            return ingredient;
        }

        String getNormalizedUnit() {
            return normalizedUnit;
        }

        Double getWeightInGrams() {
            return weightInGrams;
        }

        boolean isEstimatedWeight() {
            return estimatedWeight;
        }

        String getLookupName() {
            return lookupName;
        }

        String getRequestedPortionUnit() {
            return requestedPortionUnit;
        }

        boolean isAssumedPortionResolved() {
            return assumedPortionResolved;
        }

        boolean needsPortionWeight() {
            return weightInGrams == null && requestedPortionUnit != null;
        }

        boolean requiresNutrition() {
            return weightInGrams != null || needsPortionWeight();
        }

        boolean requiresSeasoning() {
            final String unit = measurementKey(normalizedUnit);
            return DEFAULT_TEASPOONS.containsKey(unit)
                    && !"splash".equals(unit);
        }

        String missingWeightNote() {
            if (Ingredient.isPackageUnit(normalizedUnit)
                    && ingredient.hasKnownQuantity()) {
                return "No documented " + normalizedUnit + " weight for "
                        + ingredient.getName() + ".";
            }
            return ingredient.hasKnownQuantity()
                    ? ingredient.getName() + " uses an unsupported weight unit."
                    : ingredient.getName() + " has an unknown quantity.";
        }
    }

    /** Interprets a count or package descriptor in an ingredient name. */
    private static final class CountInterpretation {
        /** Food name after interpreting the descriptor. */
        private final String foodName;
        /** Canonical unit to look up. */
        private final String requestedUnit;

        private CountInterpretation(final String food, final String unit) {
            this.foodName = food;
            this.requestedUnit = unit;
        }
    }
}
