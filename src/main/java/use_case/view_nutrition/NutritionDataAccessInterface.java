package use_case.view_nutrition;

import java.util.Optional;
import java.util.Set;

/**
 * Finds per-100-gram nutrition and documented portions for the same food.
 * A successful lookup can contain partial nutrients or portions. Empty means
 * there is no matching food. Search failures are reported as unchecked errors.
 */
@FunctionalInterface
public interface NutritionDataAccessInterface {

    /**
     * Finds nutrition for the requested food.
     *
     * @param ingredientName non-blank food name
     * @return matched nutrition, or empty if no match is available
     * @throws RuntimeException if a lookup error prevents a valid result
     */
    Optional<IngredientNutritionData> findNutrition(String ingredientName);

    /**
     * Looks up nutrition and requests the listed portions for the matched food.
     * Portion data is best effort. The default returns the ordinary lookup
     * result, which may already include documented portions. If portion lookup
     * is unavailable, implementations may return the verified nutrition and
     * any portion data already obtained, marked with
     * {@link IngredientNutritionData#isPortionLookupFailed()}.
     *
     * @param ingredientName non-blank food name
     * @param requestedUnits canonical portion units, possibly an empty set
     * @return matched nutrition and available portions, or empty if unmatched
     * @throws RuntimeException if a lookup error prevents a valid result
     */
    default Optional<IngredientNutritionData> findNutritionWithPortions(
            final String ingredientName, final Set<String> requestedUnits) {
        return findNutrition(ingredientName);
    }

    /**
     * Requests a seasoning match with documented portions where available.
     * Providers with seasoning-specific matching may return empty when no
     * such match exists. The default uses the ordinary portion lookup for
     * the same food. Callers may use a result for seasoning weight conversion
     * only when {@link IngredientNutritionData#isSeasoning()} is true.
     *
     * @param ingredientName non-blank food name
     * @param requestedUnits canonical portion units, possibly an empty set
     * @return matched nutrition with its original classification, or empty
     * @throws RuntimeException if a lookup error prevents a valid result
     */
    default Optional<IngredientNutritionData> findSeasoningWithPortions(
            final String ingredientName, final Set<String> requestedUnits) {
        return findNutritionWithPortions(ingredientName, requestedUnits);
    }
}
