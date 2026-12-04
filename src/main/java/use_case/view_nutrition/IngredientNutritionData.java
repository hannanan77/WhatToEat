package use_case.view_nutrition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import entity.Ingredient;

/**
 * Nutrition values for 100 grams of an ingredient.
 * A null value means that the individual nutrient is unavailable.
 */
public class IngredientNutritionData {

    private final Double caloriesKcalPer100g;
    private final Double proteinGPer100g;
    private final Double carbohydratesGPer100g;
    private final Double fatGPer100g;
    private final boolean estimatedNutritionData;
    private final String note;
    private final Map<String, Double> portionWeightsG;
    private final boolean seasoning;
    private final Double categoryDensityGPerMl;
    /** Opaque identity of the selected record in its provider. */
    private final String selectedFoodIdentity;
    /** Safe explanation for a failed secondary request, or null. */
    private final String portionLookupIssue;

    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGPer100g,
                                   Double carbohydratesGPer100g,
                                   Double fatGPer100g,
                                   boolean estimatedNutritionData,
                                   String note) {
        this(caloriesKcalPer100g, proteinGPer100g, carbohydratesGPer100g,
                fatGPer100g, estimatedNutritionData, note,
                Collections.emptyMap(), false);
    }

    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGPer100g,
                                   Double carbohydratesGPer100g,
                                   Double fatGPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG) {
        this(caloriesKcalPer100g, proteinGPer100g, carbohydratesGPer100g,
                fatGPer100g, estimatedNutritionData, note, portionWeightsG, false);
    }

    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGPer100g,
                                   Double carbohydratesGPer100g,
                                   Double fatGPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG,
                                   boolean seasoning) {
        this(caloriesKcalPer100g, proteinGPer100g, carbohydratesGPer100g,
                fatGPer100g, estimatedNutritionData, note, portionWeightsG, seasoning, null);
    }

    public IngredientNutritionData(Double caloriesKcalPer100g,
                                   Double proteinGPer100g,
                                   Double carbohydratesGPer100g,
                                   Double fatGPer100g,
                                   boolean estimatedNutritionData,
                                   String note,
                                   Map<String, Double> portionWeightsG,
                                   boolean seasoning,
                                   Double categoryDensityGPerMl) {
        validateNutrient(caloriesKcalPer100g);
        validateNutrient(proteinGPer100g);
        validateNutrient(carbohydratesGPer100g);
        validateNutrient(fatGPer100g);

        this.caloriesKcalPer100g = caloriesKcalPer100g;
        this.proteinGPer100g = proteinGPer100g;
        this.carbohydratesGPer100g = carbohydratesGPer100g;
        this.fatGPer100g = fatGPer100g;
        this.estimatedNutritionData = estimatedNutritionData;
        this.note = note == null || note.isBlank() ? null : note.trim();
        this.portionWeightsG = validatedPortionWeights(portionWeightsG);
        this.seasoning = seasoning;
        this.categoryDensityGPerMl = categoryDensityGPerMl;
        this.selectedFoodIdentity = null;
        this.portionLookupIssue = null;
    }

    private IngredientNutritionData(
            final IngredientNutritionData source,
            final Map<String, Double> portions,
            final Double density, final String identity,
            final String portionIssue) {
        this.caloriesKcalPer100g = source.caloriesKcalPer100g;
        this.proteinGPer100g = source.proteinGPer100g;
        this.carbohydratesGPer100g = source.carbohydratesGPer100g;
        this.fatGPer100g = source.fatGPer100g;
        this.estimatedNutritionData = source.estimatedNutritionData;
        this.note = source.note;
        this.portionWeightsG = validatedPortionWeights(portions);
        this.seasoning = source.seasoning;
        this.categoryDensityGPerMl = density;
        this.selectedFoodIdentity = identity;
        this.portionLookupIssue = portionIssue;
    }

    /**
     * Copies the nutrition values with the lookup's portions and references.
     * @param portions documented gram weights by unit
     * @param density documented category density, or null if absent
     * @param identity opaque identity scoped to the provider, or null if absent
     * @return a new nutrition result retaining the original nutrient values
     */
    public IngredientNutritionData withLookupDetails(
            final Map<String, Double> portions,
            final Double density, final String identity) {
        return new IngredientNutritionData(this, portions, density, identity,
                portionLookupIssue);
    }

    /**
     * Marks a failed portion request while retaining verified information.
     * @return a result with the same nutrition, portions and identity
     */
    public IngredientNutritionData withPortionLookupFailure() {
        return withPortionLookupFailure(
                "Some portion details could not be loaded.");
    }

    /**
     * Marks a portion request as failed with a user-facing explanation.
     * @param message safe explanation of the failed portion request
     * @return the verified nutrition and portion data with the issue attached
     */
    public IngredientNutritionData withPortionLookupFailure(
            final String message) {
        return new IngredientNutritionData(this, portionWeightsG,
                categoryDensityGPerMl, selectedFoodIdentity,
                Objects.requireNonNull(message));
    }

    /**
     * Provides feedback about a failed secondary portion request.
     * @return the safe feedback, or null when portions did not fail
     */
    public String getPortionLookupIssue() {
        return portionLookupIssue;
    }

    /**
     * Indicates whether portion information could not be fully retrieved.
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
        return proteinGPer100g;
    }

    public Double getCarbohydratesGPer100g() {
        return carbohydratesGPer100g;
    }

    public Double getFatGPer100g() {
        return fatGPer100g;
    }

    public boolean isEstimatedNutritionData() {
        return estimatedNutritionData;
    }

    public String getNote() {
        return note;
    }

    /**
     * Looks up the gram weight of one documented household or count portion.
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
     * @param unit canonical portion unit, or null when no unit is known
     * @return the documented weight in grams, or empty if unavailable
     */
    public Optional<Double> getCountPortionWeightG(final String unit) {
        return getPortionWeightG(unit);
    }

    /**
     * Provides the documented portions attached to the matched food.
     * @return an unmodifiable map of portion units to gram weights
     */
    public Map<String, Double> getPortionWeightsG() {
        return portionWeightsG;
    }

    /**
     * Returns the identity to use for record-specific weight references.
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
     * @return grams per millilitre, or null if no density was supplied
     */
    public Double getCategoryDensityGPerMl() {
        return categoryDensityGPerMl;
    }

    /**
     * Returns a count weight only when the data source supplied one
     * unambiguous discrete portion.
     * @return its gram weight, or empty if no unique count portion exists
     */
    public Optional<Double> getUnambiguousCountPortionWeightG() {
        return getUnambiguousCountPortionUnit().map(portionWeightsG::get);
    }

    /**
     * Identifies the unit when exactly one count portion is documented.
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
