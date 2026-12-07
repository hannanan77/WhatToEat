package use_case.view_nutrition;

import entity.Ingredient;
import java.util.Optional;

/** Supplies documented weights from ingredient and recipe references. */
public interface IngredientWeightLookup {

    /**
     * Looks up a reference specific to the recipe and its measurement.
     *
     * @param recipeId recipe identifier
     * @param ingredient ingredient with its source measurement
     * @param knownServings explicit or inferred count, or null if unavailable
     * @return a lookup food with total grams, or empty if no reference applies
     * @throws RuntimeException if a lookup error prevents a valid result
     */
    default Optional<Ingredient> findRecipePortion(
            final String recipeId, final Ingredient ingredient,
            final Integer knownServings) {
        return Optional.empty();
    }

    /**
     * Estimates grams from a documented weight for the given food and unit.
     * Use the selected record reference first when one is available, then
     * fall back to the food name.
     *
     * @param ingredient food and measurement with a known positive amount
     * @param selectedFoodIdentity identity from this nutrition result, if any
     * @return positive finite total grams, or empty if no reference applies
     * @throws RuntimeException if a lookup error prevents a valid result
     */
    default Optional<Double> estimateWeightInGrams(
            final Ingredient ingredient,
            final Optional<String> selectedFoodIdentity) {
        return Optional.empty();
    }
}
