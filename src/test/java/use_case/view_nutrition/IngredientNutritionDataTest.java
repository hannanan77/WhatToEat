package use_case.view_nutrition;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IngredientNutritionDataTest {

    @Test
    void treatsMissingValuesAndBlankNotesAsAbsentButKeepsKnownZero() {
        final IngredientNutritionData nutrition = new IngredientNutritionData(
                0.0, null, null, null, false, " \t ", null);
        assertEquals(0.0, nutrition.getCaloriesKcalPer100g());
        assertNull(nutrition.getProteinGPer100g());
        assertNull(nutrition.getNote());
        assertTrue(nutrition.getPortionWeightsG().isEmpty());
        assertTrue(nutrition.getPortionWeightG(null).isEmpty());
        assertTrue(nutrition.getPortionWeightG("").isEmpty());
        assertTrue(nutrition.getPortionWeightG("crate").isEmpty());
        assertTrue(nutrition.getSelectedFoodIdentity().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsNegativeOrNonfiniteNutrients(double value) {
        assertThrows(IllegalArgumentException.class,
                () -> new IngredientNutritionData(0.0, value, 0.0, 0.0,
                        false, null));
    }

    @ParameterizedTest
    @MethodSource("invalidPortions")
    void rejectsInvalidDocumentedPortions(String unit, Double grams) {
        final Map<String, Double> portions = Collections.singletonMap(unit, grams);
        assertThrows(IllegalArgumentException.class,
                () -> new IngredientNutritionData(80.0, 2.0, 10.0, 1.0,
                        false, null, portions));
    }

    private static Stream<Arguments> invalidPortions() {
        return Stream.of(Arguments.of(null, 12.0), Arguments.of(" ", 12.0),
                Arguments.of("cup", null), Arguments.of("cup", Double.NaN),
                Arguments.of("cup", Double.POSITIVE_INFINITY),
                Arguments.of("cup", 0.0), Arguments.of("cup", -1.0));
    }

    @Test
    void twoCountPortionsAreAmbiguousAndRemainIndividuallyAvailable() {
        final IngredientNutritionData nutrition = new IngredientNutritionData(
                80.0, 2.0, 10.0, 1.0, false, null,
                Map.of("pc", 110.0, "slice", 30.0, "cup", 90.0));
        assertTrue(nutrition.getUnambiguousCountPortionUnit().isEmpty());
        assertTrue(nutrition.getUnambiguousCountPortionWeightG().isEmpty());
        assertEquals(Optional.of(30.0), nutrition.getCountPortionWeightG("slice"));
        assertEquals(Optional.of(110.0), nutrition.getPortionWeightG("pc"));
    }

    @Test
    void copiesDocumentedPortionsAndPreservesIdentityAfterAPortionFailure() {
        final Map<String, Double> portions = new LinkedHashMap<>();
        portions.put(" slice ", 30.0);
        final IngredientNutritionData original = new IngredientNutritionData(
                80.0, 2.0, 10.0, 1.0, true, "  Reference record  ");
        final IngredientNutritionData matched = original.withLookupDetails(
                portions, 0.8, "provider:123");
        final IngredientNutritionData partial = matched.withPortionLookupFailure();
        portions.clear();

        assertTrue(original.getPortionWeightsG().isEmpty());
        assertTrue(original.getSelectedFoodIdentity().isEmpty());
        assertFalse(matched.isPortionLookupFailed());
        assertTrue(partial.isPortionLookupFailed());
        assertEquals(Optional.of("provider:123"), partial.getSelectedFoodIdentity());
        assertEquals(Optional.of("slice"), partial.getUnambiguousCountPortionUnit());
        assertEquals(Optional.of(30.0), partial.getUnambiguousCountPortionWeightG());
        assertEquals(0.8, partial.getCategoryDensityGPerMl());
        assertEquals(80.0, partial.getCaloriesKcalPer100g());
        assertTrue(partial.isEstimatedNutritionData());
        assertEquals("Reference record", partial.getNote());
        assertThrows(UnsupportedOperationException.class,
                () -> partial.getPortionWeightsG().put("cup", 90.0));
    }
}
