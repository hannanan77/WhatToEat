package data_access.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Ingredient;
import java.io.ByteArrayInputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientNutritionData;

class IngredientReferenceStoreTest {

    private static final String HEADER = "food\tmeasure\tvalue\n";

    @Test
    void bundledReferenceFileIsAvailableAndPreservesKnownWeights() {
        IngredientReferenceStore references = IngredientReferenceStore.loadResource();
        assertEquals(110.0, references.weights("Yellow Onion").get("pc"));
        assertEquals(16.5, references.recipePortion("themealdb-53211",
                new Ingredient("Lime", null, "to serve"), 3).orElseThrow().getQuantity());
    }

    @Test
    void referenceRowsPreserveUnitsAndSeparateNutritionAndDensity() {
        IngredientReferenceStore store = load("# source note\n\n"
                + "Celery\tkcal_per_100g\t0\n"
                + "Celery\tprotein_per_100g\t1\n"
                + "Celery\tcarbs_per_100g\t2\n"
                + "Celery\tfat_per_100g\t0.1\n"
                + "Celery\tdensity_g_per_ml\t0.75\n"
                + "Celery\tcup\t100\n"
                + "Celery salt\tkcal_per_100g\t30\n"
                + "Celery salt\tprotein_per_100g\t1\n"
                + "Celery salt\tcarbs_per_100g\t2\n"
                + "Celery salt\tfat_per_100g\t3\n"
                + "Celery salt\tseasoning\t1\n"
                + "Celery salt\ttsp\t4\n");
        IngredientNutritionData celery = store.nutrition("CELERY", false).orElseThrow();
        final IngredientNutritionData salt = store.nutrition("celery salt", true).orElseThrow();

        assertEquals(0.0, celery.getCaloriesKcalPer100g());
        assertEquals(Map.of("cup", 100.0), celery.getPortionWeightsG());
        assertEquals(0.75, celery.getCategoryDensityGPerMl());
        assertEquals(0.75, store.density("celery"));
        assertTrue(celery.isEstimatedNutritionData());
        assertTrue(store.nutrition("celery", true).isEmpty());
        assertTrue(salt.isSeasoning());
        assertEquals(Map.of("tsp", 4.0), salt.getPortionWeightsG());
        assertTrue(store.nutrition("unknown food", false).isEmpty());
        assertNull(store.density("unknown food"));
        assertThrows(UnsupportedOperationException.class,
                () -> store.weights("celery").put("pc", 10.0));
    }

    @Test
    void recipeReferencesRequireTheMatchingMeasurementAndKnownServingCount() {
        IngredientReferenceStore store = load("recipe:test|lime\tto serve|raw lime juice\t3\n"
                + "recipe:test|flour\tcup|wheat flour\t120\n");
        Ingredient lime = new Ingredient("lime", null, "to serve");
        assertTrue(store.recipePortion("test", lime, null).isEmpty());
        assertTrue(store.recipePortion("test",
                new Ingredient("lime", 1.0, "to serve"), 4).isEmpty());
        assertTrue(store.recipePortion("different", lime, 4).isEmpty());
        assertTrue(store.recipePortion("test",
                new Ingredient("flour", 1.0, "tbsp"), 4).isEmpty());
        Ingredient converted = store.recipePortion("test",
                new Ingredient("flour", 0.5, "cup"), null).orElseThrow();
        assertEquals("wheat flour", converted.getName());
        assertEquals(60.0, converted.getQuantity());
        assertEquals("g", converted.getUnit());
    }

    @Test
    void missingStreamAndWrongHeaderAreReported() {
        assertThrows(IllegalStateException.class, () -> IngredientReferenceStore.load(null));
        assertThrows(UncheckedIOException.class, () -> IngredientReferenceStore.load(
                stream("food\tweight\n")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"celery\tcup", "celery\tcup\t0", "celery\tcup\t-1",
            "celery\tcup\tNaN", "celery\tcup\tInfinity"})
    void malformedRowsAndInvalidWeightsFailLoading(String row) {
        assertThrows(UncheckedIOException.class, () -> load(row));
    }

    @Test
    void nonNumericWeightRetainsTheExistingParseError() {
        assertThrows(NumberFormatException.class, () -> load("celery\tcup\tunknown"));
    }

    @Test
    void recipePortionRejectsTotalsOutsideTheRepresentableWeightRange() {
        IngredientReferenceStore store = load(
                "recipe:test|flour\tcup|wheat flour\t" + Double.MAX_VALUE + "\n"
                        + "recipe:test|oil\tcup|olive oil\t" + Double.MIN_VALUE + "\n");
        assertTrue(store.recipePortion("test",
                new Ingredient("flour", 2.0, "cup"), null).isEmpty());
        assertTrue(store.recipePortion("test",
                new Ingredient("oil", 0.5, "cup"), null).isEmpty());
    }

    private static IngredientReferenceStore load(String rows) {
        return IngredientReferenceStore.load(stream(HEADER + rows));
    }

    private static ByteArrayInputStream stream(String contents) {
        return new ByteArrayInputStream(contents.getBytes(StandardCharsets.UTF_8));
    }
}
