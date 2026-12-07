package use_case.view_nutrition;

import entity.Ingredient;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Nutrition values for 100 grams of an ingredient.
 * A null value means that the individual nutrient is unavailable.
 */
public class IngredientNutritionData {

    private final Double caloriesKcalPer100g;
    private final Double proteinGramsPer100g;
    private final Double carbohydrateGramsPer100g;
    private final Double fatGramsPer100g;
    private final boolean estimatedNutritionData;
    private final String note;
    private final Map<String, Double> portionWeightsG;
    private final boolean seasoning;
    private final Double categoryDensityGramsPerMillilitre;
    /** Opaque identity of the selected record in its provider. */
    private final String selectedFoodIdentity;
    /** Safe explanation for a failed secondary request, or null. */
    private final String portionLookupIssue;

    /**
     * Creates a nutrition record without portion information.
     *
     * @param caloriesKcalPer100g energy in kilocalories per 100 grams, or null if unavailable
     * @param proteinGramsPer100g grams of protein per 100 grams, or null if unavailable
     * @param carbohydrateGramsPer100g grams of carbohydrates per 100 grams, or null if unavailable
     * @param fatGramsPer100g grams of fat per 100 grams, or null if unavailable
     * @param estimatedNutritionData whether the nutrient values are estimates
     * @param note optional source or estimation note
     * @throws IllegalArgumentException if a nutrient value is negative or nonfinite
     */
    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGramsPer100g,
                                   Double carbohydrateGramsPer100g,
                                   Double fatGramsPer100g,
                                   boolean estimatedNutritionData,
                                   String note) {
        this(caloriesKcalPer100g, proteinGramsPer100g, carbohydrateGramsPer100g,
                fatGramsPer100g, estimatedNutritionData, note,
                Collections.emptyMap(), false);
    }

    /**
     * Creates a nutrition record with documented portions for an ordinary ingredient.
     *
     * @param caloriesKcalPer100g energy in kilocalories per 100 grams, or null if unavailable
     * @param proteinGramsPer100g grams of protein per 100 grams, or null if unavailable
     * @param carbohydrateGramsPer100g grams of carbohydrates per 100 grams, or null if unavailable
     * @param fatGramsPer100g grams of fat per 100 grams, or null if unavailable
     * @param estimatedNutritionData whether the nutrient values are estimates
     * @param note optional source or estimation note
     * @param portionWeightsG documented portion weights in grams
     * @throws IllegalArgumentException if a nutrient value is negative or nonfinite,
     *         or a supplied portion has no unit or a nonpositive or nonfinite weight
     */
    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGramsPer100g,
                                   Double carbohydrateGramsPer100g,
                                   Double fatGramsPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG) {
        this(caloriesKcalPer100g, proteinGramsPer100g, carbohydrateGramsPer100g,
                fatGramsPer100g, estimatedNutritionData, note, portionWeightsG, false);
    }

    /**
     * Creates a nutrition record with documented portions and a seasoning flag.
     *
     * @param caloriesKcalPer100g energy in kilocalories per 100 grams, or null if unavailable
     * @param proteinGramsPer100g grams of protein per 100 grams, or null if unavailable
     * @param carbohydrateGramsPer100g grams of carbohydrates per 100 grams, or null if unavailable
     * @param fatGramsPer100g grams of fat per 100 grams, or null if unavailable
     * @param estimatedNutritionData whether the nutrient values are estimates
     * @param note optional source or estimation note
     * @param portionWeightsG documented portion weights in grams
     * @param seasoning whether the selected food is treated as a seasoning
     * @throws IllegalArgumentException if a nutrient value is negative or nonfinite,
     *         or a supplied portion has no unit or a nonpositive or nonfinite weight
     */
    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGramsPer100g,
                                   Double carbohydrateGramsPer100g,
                                   Double fatGramsPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG,
                                   boolean seasoning) {
        this(caloriesKcalPer100g, proteinGramsPer100g, carbohydrateGramsPer100g,
                fatGramsPer100g, estimatedNutritionData, note, portionWeightsG, seasoning, null);
    }

    /**
     * Creates a nutrition record with portions, seasoning status, and optional density.
     *
     * @param caloriesKcalPer100g energy in kilocalories per 100 grams, or null if unavailable
     * @param proteinGramsPer100g grams of protein per 100 grams, or null if unavailable
     * @param carbohydrateGramsPer100g grams of carbohydrates per 100 grams, or null if unavailable
     * @param fatGramsPer100g grams of fat per 100 grams, or null if unavailable
     * @param estimatedNutritionData whether the nutrient values are estimates
     * @param note optional source or estimation note
     * @param portionWeightsG documented portion weights in grams
     * @param seasoning whether the selected food is treated as a seasoning
     * @param categoryDensityGramsPerMillilitre category density in grams per millilitre, if known
     * @throws IllegalArgumentException if a nutrient value is negative or nonfinite,
     *         or a supplied portion has no unit or a nonpositive or nonfinite weight
     */
    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGramsPer100g,
                                   Double carbohydrateGramsPer100g,
                                   Double fatGramsPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG,
                                   boolean seasoning,
                                   Double categoryDensityGramsPerMillilitre) {
        validateNutrient(caloriesKcalPer100g);
        validateNutrient(proteinGramsPer100g);
        validateNutrient(carbohydrateGramsPer100g);
        validateNutrient(fatGramsPer100g);

        this.caloriesKcalPer100g = caloriesKcalPer100g;
        this.proteinGramsPer100g = proteinGramsPer100g;
        this.carbohydrateGramsPer100g = carbohydrateGramsPer100g;
        this.fatGramsPer100g = fatGramsPer100g;
        this.estimatedNutritionData = estimatedNutritionData;
        this.note = note == null || note.isBlank() ? null : note.trim();
        this.portionWeightsG = validatedPortionWeights(portionWeightsG);
        this.seasoning = seasoning;
        this.categoryDensityGramsPerMillilitre = categoryDensityGramsPerMillilitre;
        this.selectedFoodIdentity = null;
        this.portionLookupIssue = null;
    }

    private IngredientNutritionData(
            final IngredientNutritionData source,
            final Map<String, Double> portions,
            final Double density, final String identity,
            final String portionIssue) {
        this.caloriesKcalPer100g = source.caloriesKcalPer100g;
        this.proteinGramsPer100g = source.proteinGramsPer100g;
        this.carbohydrateGramsPer100g = source.carbohydrateGramsPer100g;
        this.fatGramsPer100g = source.fatGramsPer100g;
        this.estimatedNutritionData = source.estimatedNutritionData;
        this.note = source.note;
        this.portionWeightsG = validatedPortionWeights(portions);
        this.seasoning = source.seasoning;
        this.categoryDensityGramsPerMillilitre = density;
        this.selectedFoodIdentity = identity;
        this.portionLookupIssue = portionIssue;
    }

    /**
     * Copies the nutrition values with the lookup's portions and references.
     *
     * @param portions documented gram weights by unit
     * @param density documented category density, or null if absent
     * @param identity opaque identity scoped to the provider, or null if absent
     * @return a new nutrition result retaining the original nutrient values
     * @throws IllegalArgumentException if a supplied portion has no unit or an invalid weight
     */
    public IngredientNutritionData withLookupDetails(
            final Map<String, Double> portions,
            final Double density, final String identity) {
        return new IngredientNutritionData(this, portions, density, identity,
                portionLookupIssue);
    }

    /**
     * Marks a failed portion request while retaining verified information.
     *
     * @return a result with the same nutrition, portions and identity
     */
    public IngredientNutritionData withPortionLookupFailure() {
        return withPortionLookupFailure(
                "Some portion details could not be loaded.");
    }

    /**
     * Marks a portion request as failed with a user-facing explanation.
     *
     * @param message safe explanation of the failed portion request
     * @return the verified nutrition and portion data with the issue attached
     * @throws NullPointerException if the message is null
     */
    public IngredientNutritionData withPortionLookupFailure(
            final String message) {
        return new IngredientNutritionData(this, portionWeightsG,
                categoryDensityGramsPerMillilitre, selectedFoodIdentity,
                Objects.requireNonNull(message));
    }

    /**
     * Provides feedback about a failed secondary portion request.
     *
     * @return the safe feedback, or null when portions did not fail
     */
    public String getPortionLookupIssue() {
        return portionLookupIssue;
    }

    /**
     * Indicates whether portion information could not be fully retrieved.
     *
     * @return true after a failed portion request
     */
    public boolean isPortionLookupFailed() {
        return portionLookupIssue != null;
    }

    private Map<String, Double> validatedPortionWeights(
            Map<String, Double> portionWeights) {
        if (portionWeights == null || portionWeights.isEmpty()) {
            return Collections.emptyMap();
        }
        final Map<String, Double> validated = new LinkedHashMap<>();
        for (Map.Entry<String, Double> entry : portionWeights.entrySet()) {
            final String unit = entry.getKey();
            final Double grams = entry.getValue();
            if (unit == null || unit.isBlank() || grams == null
                    || !Double.isFinite(grams) || grams <= 0.0) {
                throw new IllegalArgumentException(
                        "Portion weights require a unit and a positive gram weight.");
            }
            validated.put(unit.trim(), grams);
        }
        return Collections.unmodifiableMap(validated);
    }

    private void validateNutrient(Double value) {
        if (value != null && (!Double.isFinite(value) || value < 0.0)) {
            throw new IllegalArgumentException(
                    "Known nutrient values must be non-negative and finite.");
        }
    }

    public Double getCaloriesKcalPer100g() {
        return caloriesKcalPer100g;
    }

    public Double getProteinGPer100g() {
        return proteinGramsPer100g;
    }

    public Double getCarbohydratesGPer100g() {
        return carbohydrateGramsPer100g;
    }

    public Double getFatGPer100g() {
        return fatGramsPer100g;
    }

    public boolean isEstimatedNutritionData() {
        return estimatedNutritionData;
    }

    public String getNote() {
        return note;
    }

    /**
     * Looks up the gram weight of one documented household or count portion.
     *
     * @param unit canonical portion unit, or null when no unit is known
     * @return the documented weight in grams, or empty if unavailable
     */
    public Optional<Double> getPortionWeightG(final String unit) {
        if (unit == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(portionWeightsG.get(unit));
    }

    /**
     * Looks up a documented count portion for existing count-based callers.
     *
     * @param unit canonical portion unit, or null when no unit is known
     * @return the documented weight in grams, or empty if unavailable
     */
    public Optional<Double> getCountPortionWeightG(final String unit) {
        return getPortionWeightG(unit);
    }

    /**
     * Provides the documented portions attached to the matched food.
     *
     * @return an unmodifiable map of portion units to gram weights
     */
    public Map<String, Double> getPortionWeightsG() {
        return portionWeightsG;
    }

    /**
     * Returns the identity to use for record-specific weight references.
     *
     * @return the provider's opaque identity, or empty if none was supplied
     */
    public Optional<String> getSelectedFoodIdentity() {
        return Optional.ofNullable(selectedFoodIdentity);
    }

    public boolean isSeasoning() {
        return seasoning;
    }

    /**
     * Provides the average density for the matched food's category.
     *
     * @return grams per millilitre, or null if no density was supplied
     */
    public Double getCategoryDensityGPerMl() {
        return categoryDensityGramsPerMillilitre;
    }

    /**
     * Returns a count weight only when the data source supplied one
     * unambiguous discrete portion.
     *
     * @return its gram weight, or empty if no unique count portion exists
     */
    public Optional<Double> getUnambiguousCountPortionWeightG() {
        return getUnambiguousCountPortionUnit().map(portionWeightsG::get);
    }

    /**
     * Identifies the unit when exactly one count portion is documented.
     *
     * @return the unit, or empty if no unique count portion exists
     */
    public Optional<String> getUnambiguousCountPortionUnit() {
        String foundUnit = null;
        for (String unit : portionWeightsG.keySet()) {
            if (Ingredient.isCountUnit(unit)) {
                if (foundUnit != null) {
                    return Optional.empty();
                }
                foundUnit = unit;
            }
        }
        if (foundUnit == null) {
            return Optional.empty();
        }
        return Optional.of(foundUnit);
    }
}
