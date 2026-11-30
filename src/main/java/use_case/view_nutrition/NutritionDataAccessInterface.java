package use_case.view_nutrition;

import java.util.Optional;
import java.util.Set;

import entity.Ingredient;

/**
 * Provides ingredient nutrition without depending on a particular API.
 */
public interface NutritionDataAccessInterface {

    /**
     * Finds available per-100-gram nutrition data for an ingredient name.
     */
    Optional<IngredientNutritionData> findNutrition(String ingredientName);

    /**
     * Finds nutrition together with food-specific discrete portion weights.
     * Data sources that do not provide portions can use the normal lookup.
     */
    default Optional<IngredientNutritionData> findNutritionWithPortions(
            String ingredientName) {
        return findNutrition(ingredientName);
    }

    /**
     * Finds nutrition with the requested food-specific household portions.
     * Implementations can avoid a details request when search data already
     * contains every requested unit.
     */
    default Optional<IngredientNutritionData> findNutritionWithPortions(
            String ingredientName, Set<String> requestedUnits) {
        return findNutritionWithPortions(ingredientName);
    }

    /** Finds a seasoning when the measurement implies seasoning use. */
    default Optional<IngredientNutritionData> findSeasoningWithPortions(
            String ingredientName, Set<String> requestedUnits) {
        return findNutritionWithPortions(ingredientName, requestedUnits);
    }

    /**
     * Supplies a recipe-specific food name and total gram estimate for a source measurement.
     */
    default Optional<Ingredient> findRecipePortion(String recipeId, Ingredient ingredient,
                                                    Integer knownServings) {
        return Optional.empty();
    }

    /**
     * Supplies a reliable total weight estimate when direct conversion is not possible.
     * Returning an empty value keeps the ingredient weight unavailable.
     */
    default Optional<Double> estimateWeightInGrams(Ingredient ingredient) {
        return Optional.empty();
    }
}
