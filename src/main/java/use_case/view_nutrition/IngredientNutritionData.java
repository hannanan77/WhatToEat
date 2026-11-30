package use_case.view_nutrition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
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

    /** Returns a food-specific household or count weight supplied by the data source. */
    public Optional<Double> getPortionWeightG(String unit) {
        if (unit == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(portionWeightsG.get(unit));
    }

    /** Retained for compatibility with existing count-based callers. */
    public Optional<Double> getCountPortionWeightG(String unit) {
        return getPortionWeightG(unit);
    }

    public Map<String, Double> getPortionWeightsG() {
        return portionWeightsG;
    }

    public boolean isSeasoning() {
        return seasoning;
    }

    /** Returns the documented category-average density, if applicable. */
    public Double getCategoryDensityGPerMl() {
        return categoryDensityGPerMl;
    }

    /**
     * Returns a count weight only when the data source supplied one
     * unambiguous discrete portion.
     */
    public Optional<Double> getUnambiguousCountPortionWeightG() {
        return getUnambiguousCountPortionUnit().map(portionWeightsG::get);
    }

    /** Returns the unit paired with the unambiguous discrete portion. */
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
