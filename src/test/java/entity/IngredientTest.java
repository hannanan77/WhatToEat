package entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IngredientTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " \t ")
    void rejectsMissingOrBlankNames(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new Ingredient(name, 1.0, "g"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " \t ")
    void rejectsMissingOrBlankUnits(String unit) {
        assertThrows(IllegalArgumentException.class,
                () -> new Ingredient("Rice", 1.0, unit));
        assertNull(Ingredient.normalizeUnitToken(unit));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void rejectsInvalidKnownQuantities(double quantity) {
        assertThrows(IllegalArgumentException.class,
                () -> new Ingredient("Rice", quantity, "g"));
    }

    @Test
    void recoversAWholeNumberAndLegacyFractionAsOneMeasurement() {
        final Ingredient saved = new Ingredient("Rice", 2.0, "– 1/2 cups");
        final Ingredient recovered = saved.recoverSavedMixedMeasure();
        assertEquals("Rice", recovered.getName());
        assertEquals(2.5, recovered.getQuantity());
        assertEquals("cup", recovered.getUnit());
        assertEquals("– 1/2 cups", saved.getUnit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 1/2 crates", "- 0/2 cups", "- 2/2 cups", "- 1/0 cups"})
    void keepsLegacyMeasurementsWithAnInvalidFractionOrUnit(String unit) {
        final Ingredient saved = new Ingredient("Rice", 2.0, unit);
        assertSame(saved, saved.recoverSavedMixedMeasure());
    }

    @Test
    void keepsLegacyMeasurementWhenTheDenominatorExceedsTheFiniteRange() {
        final String unit = "- 1/" + "9".repeat(310) + " cups";
        final Ingredient saved = new Ingredient("Rice", 2.0, unit);
        assertSame(saved, saved.recoverSavedMixedMeasure());
    }

    @Test
    void legacyRecoveryRequiresAKnownWholeNumber() {
        final Ingredient unknown = new Ingredient("Rice", null, "- 1/2 cups");
        final Ingredient alreadyFractional = new Ingredient("Rice", 1.5, "- 1/2 cups");
        assertSame(unknown, unknown.recoverSavedMixedMeasure());
        assertSame(alreadyFractional, alreadyFractional.recoverSavedMixedMeasure());
    }

    @ParameterizedTest
    @CsvSource({"box, box", " BOXES , box", "bunch, bunch", "bunches, bunch",
            "cup, cup", "cups, cup", "fluid ounces, fl oz"})
    void normalizesRecognizedSingularAndPluralMeasures(String input, String unit) {
        assertEquals(unit, Ingredient.normalizeUnitToken(input));
    }

    @Test
    void missingOrUnsupportedUnitsHaveNoVolumeConversion() {
        assertNull(Ingredient.normalizeUnitToken("dishes"));
        assertNull(Ingredient.millilitresPerUnit(null));
        assertNull(Ingredient.millilitresPerUnit("box"));
        assertEquals(236.59, Ingredient.millilitresPerUnit("cup"));
    }
}
