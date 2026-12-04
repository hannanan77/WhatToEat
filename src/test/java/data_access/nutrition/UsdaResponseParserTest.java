package data_access.nutrition;

import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientNutritionData;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsdaResponseParserTest {

    private static final double TOLERANCE = 0.000_001;
    private final UsdaResponseParser parser = new UsdaResponseParser();

    @Test
    void searchResponseRequiresAFoodsArrayAndDetailsRequireAJsonObject() {
        assertEquals(0, parser.searchResults("{\"foods\":[]}").length());
        assertThrows(JSONException.class, () -> parser.searchResults("{\"foods\":{}}"));
        assertThrows(JSONException.class, () -> parser.searchResults("{}"));
        assertThrows(JSONException.class, () -> parser.detailPortions("not JSON"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Spices and Herbs", "Herbs", "Baking seasonings"})
    void mapsNutrientIdsUnitsAndPriorityFromTheSelectedFood(String category) {
        JSONObject record = new JSONObject()
                .put("fdcId", 10L)
                .put("description", " Pepper, black ")
                .put("foodCategory", new JSONObject().put("description", category))
                .put("foodNutrients", new JSONArray()
                        .put(JSONObject.NULL)
                        .put(nutrient(1003, "G", JSONObject.NULL))
                        .put(nutrient(1003, "G", "unknown"))
                        .put(nutrient(1003, "G", -1))
                        .put(nutrient(1008, "KCAL", 180))
                        .put(nutrient(2048, "kcal", 190))
                        .put(nutrient(2047, "KJ", 800))
                        .put(nutrient(2047, "KCAL", 195))
                        .put(nutrient(1003, "mg", 800))
                        .put(nutrient(1005, "mg", 800))
                        .put(nutrient(1004, "mg", 800))
                        .put(nutrient(1004, "g", 4))
                        .put(nutrient(1005, "g", 60))
                        .put(nutrient(1003, "g", 6)));
        IngredientNutritionData data = parser.parseFood(record, true, true).orElseThrow();

        assertTrue(data.isSeasoning());
        assertTrue(data.isEstimatedNutritionData());
        assertEquals(195.0, data.getCaloriesKcalPer100g());
        assertEquals(6.0, data.getProteinGPer100g());
        assertEquals(60.0, data.getCarbohydratesGPer100g());
        assertEquals(4.0, data.getFatGPer100g());
        assertEquals("USDA FoodData Central match: Pepper, black (FDC ID 10).", data.getNote());
    }

    @Test
    void incompleteDataRemainsPartialOrIsRejectedByTheExistingCompletenessRules() {
        JSONObject partial = new JSONObject()
                .put("dataType", "SR Legacy")
                .put("foodNutrients", new JSONArray().put(nutrient(1003, "G", 2)));
        IngredientNutritionData data = parser.parseFood(partial, false, false).orElseThrow();

        assertNull(data.getCaloriesKcalPer100g());
        assertEquals(2.0, data.getProteinGPer100g());
        assertNull(data.getCarbohydratesGPer100g());
        assertNull(data.getFatGPer100g());
        assertEquals("USDA FoodData Central match: selected food.", data.getNote());
        assertFalse(data.isSeasoning());
        assertTrue(parser.parseFood(partial, false, true).isEmpty());
        assertTrue(parser.parseFood(partial.put("dataType", "Foundation"), false, false).isEmpty());
        assertTrue(parser.parseFood(new JSONObject(), false, false).isEmpty());
        assertTrue(parser.parseFood(new JSONObject().put("foodNutrients", new JSONArray()),
                false, false).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {1008, 1003, 1005, 1004})
    void rejectsEachMissingRequiredNutrientInFoundationRecords(int missing) {
        JSONArray nutrients = new JSONArray();
        for (int id : new int[] {1008, 1003, 1005, 1004}) {
            if (id != missing) {
                nutrients.put(nutrient(id, id == 1008 ? "KCAL" : "G", 10));
            }
        }
        JSONObject record = new JSONObject().put("dataType", "Foundation")
                .put("foodNutrients", nutrients);
        assertTrue(parser.parseFood(record, false, false).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {1004, 1005})
    void legacyMatchesCanRetainOnlyFatOrOnlyCarbohydrate(int id) {
        JSONObject partial = new JSONObject().put("dataType", "SR Legacy")
                .put("foodNutrients", new JSONArray().put(nutrient(id, "G", 2)));
        assertTrue(parser.parseFood(partial, false, false).isPresent());
    }

    @Test
    void extractsCompatibleVolumesAndTypicalWholeWeightsFromPortionRecords() {
        JSONObject details = new JSONObject().put("description", "Carrots, raw")
                .put("foodMeasures", new JSONArray().put(new JSONObject()
                        .put("amount", 1)
                        .put("measureUnit", new JSONObject().put("name", "tablespoon")
                                .put("abbreviation", "tbsp"))
                        .put("gramWeight", 12)))
                .put("foodPortions", new JSONArray()
                        .put(JSONObject.NULL)
                        .put(portion("1 1/2 cup", 150))
                        .put(new JSONObject().put("portionDescription", "1/4 slice")
                                .put("gramWeight", 5))
                        .put(portion("1 regular carrot", 61)
                                .put("amount", JSONObject.NULL))
                        .put(portion("1 small carrot", 40))
                        .put(portion("2 fl oz", 55))
                        .put(portion("1 fl oz yields 10 g prepared", 10))
                        .put(portion("1/0 tsp", 12))
                        .put(portion("1 pinch", 0.4))
                        .put(new JSONObject().put("amount", 0)
                                .put("measureUnitName", "tsp").put("gramWeight", 12))
                        .put(portion("1 tbsp", -5))
                        .put(portion("1 tbsp", "Infinity")));
        Map<String, Double> weights = parser.detailPortions(details.toString());

        assertEquals(100.0, weights.get("cup"));
        assertEquals(12.0, weights.get("tbsp"));
        assertEquals(20.0, weights.get("slice"));
        assertEquals(0.4, weights.get("pinch"));
        assertEquals(61.0, weights.get("pc"));
        assertEquals(55.0 / (2 * 29.5735295625), weights.get("ml"), TOLERANCE);
        assertFalse(weights.containsKey("tsp"));
    }

    @Test
    void conflictingUnspecifiedPackagesStayAmbiguousUntilATypicalSizeIsDocumented() {
        JSONArray portions = new JSONArray()
                .put(portion("1 packet", 20))
                .put(portion("1 packet", 30))
                .put(portion("1 packet", 25))
                .put(portion("1 small packet", 4));
        JSONObject record = new JSONObject().put("foodPortions", portions);
        assertFalse(parser.detailPortions(record.toString()).containsKey("packet"));

        portions.put(portion("1 regular packet", 40))
                .put(portion("1 regular packet", 40.0004))
                .put(portion("1 packet", 80));
        assertEquals(40.0, parser.detailPortions(record.toString()).get("packet"));
    }

    @Test
    void packageLabelsSupplyStandardAndDrainedWeights() {
        JSONObject details = new JSONObject().put("foodPortions", new JSONArray()
                .put(portion("1 standard packet", 40)
                        .put("measureUnitName", "undetermined"))
                .put(portion("1 can", 400))
                .put(portion("1 can drained solids", 230)));
        assertEquals(Map.of("packet", 40.0, "can", 230.0),
                parser.detailPortions(details.toString()));
    }

    @Test
    void unspecifiedAndPartialLabelsDoNotInventPortions() {
        JSONObject details = new JSONObject().put("description", "Carrots, raw")
                .put("foodPortions", new JSONArray()
                        .put(portion("1 half carrot", 30))
                        .put(portion("cup", 100))
                        .put(portion("1 g", 1))
                        .put(portion("1", 100))
                        .put(new JSONObject().put("amount", 1)
                                .put("measureUnitName", "unknown")
                                .put("gramWeight", 60)));
        assertTrue(parser.detailPortions(details.toString()).isEmpty());
    }

    @Test
    void structuredUnitsCanSupplyAWholeCountAndFluidOunceWithoutALabel() {
        JSONObject details = new JSONObject().put("foodPortions", new JSONArray()
                .put(new JSONObject().put("measureUnitName", "each").put("gramWeight", 60))
                .put(new JSONObject().put("amount", 2).put("measureUnitName", "fluid ounces")
                        .put("gramWeight", 50)));
        Map<String, Double> weights = parser.detailPortions(details.toString());

        assertEquals(60.0, weights.get("pc"));
        assertEquals(50.0 / (2 * 29.5735295625), weights.get("ml"), TOLERANCE);
        assertTrue(parser.detailPortions("{}").isEmpty());
    }

    private static JSONObject nutrient(int id, String unit, Object value) {
        return new JSONObject().put("nutrientId", id).put("unitName", unit).put("value", value);
    }

    private static JSONObject portion(String label, Object grams) {
        return new JSONObject().put("disseminationText", label).put("gramWeight", grams);
    }
}
