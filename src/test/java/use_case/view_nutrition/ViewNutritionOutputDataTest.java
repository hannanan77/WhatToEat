package use_case.view_nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import use_case.view_nutrition.ViewNutritionOutputData.DataStatus;
import use_case.view_nutrition.ViewNutritionOutputData.IngredientBreakdown;
import use_case.view_nutrition.ViewNutritionOutputData.NutritionValues;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;

class ViewNutritionOutputDataTest {

    @ParameterizedTest
    @CsvSource({"GIVEN, false", "ESTIMATED, true", "DEFAULTED, true", "UNKNOWN, false"})
    void distinguishesEstimatedAndDefaultedServingsFromGivenOrUnknown(
            ServingProvenance provenance, boolean estimated) {
        assertEquals(estimated, provenance.isEstimated());
    }

    @Test
    void detectsKnownNutritionWhenOnlyOneNutrientIsPresent() {
        assertTrue(new NutritionValues(0.0, null, null, null).hasAnyValue());
        assertTrue(new NutritionValues(null, 0.0, null, null).hasAnyValue());
        assertTrue(new NutritionValues(null, null, 0.0, null).hasAnyValue());
        assertTrue(new NutritionValues(null, null, null, 0.0).hasAnyValue());
        assertFalse(new NutritionValues(null, null, null, null).hasAnyValue());
    }

    @Test
    void compatibilityConstructorKeepsRecipeIdentityAndGivenServings() {
        final NutritionValues values = new NutritionValues(100.0, 2.0, 12.0, 5.0);
        final IngredientBreakdown row = new IngredientBreakdown("Rice", 100.0, "g",
                values, DataStatus.AVAILABLE, false, false, null);
        final List<IngredientBreakdown> rows = new ArrayList<>(List.of(row));
        final List<String> notes = new ArrayList<>(List.of("Recipe note"));
        final ViewNutritionOutputData output = new ViewNutritionOutputData(
                "rice-id", "Rice recipe", 1, values, values, rows, notes,
                true, true, false);
        rows.clear();
        notes.clear();

        assertEquals(0L, output.getRequestId());
        assertEquals("rice-id", output.getRecipeId());
        assertEquals("Rice recipe", output.getRecipeName());
        assertEquals(1, output.getServings());
        assertEquals(ServingProvenance.GIVEN, output.getServingProvenance());
        assertTrue(output.isTotalComplete());
        assertTrue(output.isPerServingAvailable());
        assertFalse(output.containsEstimates());
        assertEquals(List.of(row), output.getIngredientBreakdown());
        assertEquals(List.of("Recipe note"), output.getNotes());
        assertThrows(UnsupportedOperationException.class,
                () -> output.getIngredientBreakdown().clear());
        assertThrows(UnsupportedOperationException.class, () -> output.getNotes().clear());
    }

    @Test
    void compatibilityConstructorKeepsUnknownServingsAndPartialTotals() {
        final NutritionValues total = new NutritionValues(null, 2.0, null, null);
        final NutritionValues perServing = new NutritionValues(null, null, null, null);
        final ViewNutritionOutputData output = new ViewNutritionOutputData(
                19L, "rice-id", "Rice recipe", null, total, perServing,
                List.of(), List.of(), false, false, false);

        assertEquals(19L, output.getRequestId());
        assertNull(output.getServings());
        assertEquals(ServingProvenance.UNKNOWN, output.getServingProvenance());
        assertEquals(2.0, output.getTotalNutrition().getProteinG());
        assertFalse(output.isTotalComplete());
        assertFalse(output.isPerServingAvailable());
        assertFalse(output.getPerServingNutrition().hasAnyValue());
    }
}
