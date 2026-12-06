package use_case.view_nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Ingredient;
import entity.Recipe;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientWeightResolver.PreparedIngredient;

class IngredientWeightResolverTest {

    private static final double TOLERANCE = 0.000_001;
    private static final String RECIPE_ID = "recipe-1";

    private final ReferenceWeights references = new ReferenceWeights();
    private final IngredientWeightResolver resolver =
            new IngredientWeightResolver(references);

    @ParameterizedTest
    @CsvSource({"grams,100,g,100", "kg,0.1,kg,100", "mg,100000,mg,100",
            "lb,1,lb,453.59237", "oz,1,oz,28.349523125"})
    void explicitMassUsesEntityConversions(
            String unit, double quantity, String normalizedUnit, double grams) {
        Ingredient ingredient = new Ingredient("rice", quantity, unit);
        PreparedIngredient prepared = resolver.prepare(RECIPE_ID, ingredient, 2);

        assertSame(ingredient, prepared.getIngredient());
        assertEquals(normalizedUnit, prepared.getNormalizedUnit());
        assertEquals("rice", prepared.getLookupName());
        assertNull(prepared.getRequestedPortionUnit());
        assertFalse(prepared.needsPortionWeight());
        assertTrue(prepared.requiresNutrition());
        assertWeight(prepared, grams, false, false);
        assertSame(prepared, resolver.resolvePortionWeight(prepared, Optional.empty()));
        assertNull(references.referenceIngredient);
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 1/2 cups", "– 1/2 cups"})
    void legacyMixedMeasureIsRecoveredBeforeLookingUpRecipeReference(String unit) {
        Ingredient saved = new Ingredient("milk", 1.0, unit);
        final PreparedIngredient prepared = resolver.prepare(RECIPE_ID, saved, null);

        assertEquals(1.0, saved.getQuantity());
        assertEquals(unit, saved.getUnit());
        assertEquals(1.5, references.recipeIngredient.getQuantity());
        assertEquals("cup", references.recipeIngredient.getUnit());
        assertSame(references.recipeIngredient, prepared.getIngredient());
        assertEquals("cup", prepared.getRequestedPortionUnit());
        assertTrue(prepared.needsPortionWeight());
        assertWeight(resolve(prepared, Map.of("cup", 200.0), false, null),
                300.0, false, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 2/2 cups", "1/2 cups"})
    void malformedMixedMeasureRemainsUnsupported(String unit) {
        Ingredient saved = new Ingredient("milk", 1.0, unit);
        PreparedIngredient prepared = resolver.prepare(RECIPE_ID, saved, null);

        assertSame(saved, prepared.getIngredient());
        assertFalse(prepared.requiresNutrition());
        assertEquals("milk uses an unsupported weight unit.",
                prepared.missingWeightNote());
    }

    @ParameterizedTest
    @CsvSource({"Onion,Onion,pc", "Tomato pieces,Tomato pieces,pc",
            "Rice paper,Rice paper,pc", "Garlic cloves,Garlic,clove",
            "Bread slices,Bread,slice", "Peas packets,Peas,packet"})
    void implicitCountsKeepTheLabelAndChooseTheExistingLookup(
            String label, String lookupName, String unit) {
        PreparedIngredient prepared = prepare(label, 2.0, "unspecified");

        assertEquals(label, prepared.getIngredient().getName());
        assertEquals(lookupName, prepared.getLookupName());
        assertEquals(unit, prepared.getNormalizedUnit());
        assertEquals(unit, prepared.getRequestedPortionUnit());
        assertWeight(resolve(prepared, Map.of(unit, 10.0), false, null),
                20.0, true, true);
    }

    @Test
    void directPortionWinsOverOtherVolumesReferencesAndCategoryDensity() {
        references.weight = 70.0;
        PreparedIngredient prepared = prepare("milk", 2.0, "cups");

        assertWeight(resolve(prepared, Map.of("cup", 200.0, "tbsp", 5.0),
                false, 0.5), 400.0, false, false);
        assertNull(references.referenceIngredient);
    }

    @Test
    void spoonVolumeUsesCompatibleSpoonEvidenceBeforeReference() {
        references.weight = 300.0;
        PreparedIngredient prepared = prepare("oil", 1.0, "tbsp");
        PreparedIngredient resolved = resolve(prepared,
                Map.of("tsp", 5.0, "pc", 10.0, "cup", 11.0), false, 0.1);

        assertWeight(resolved, 5.0 * 14.79 / 4.93, false, false);
        assertNull(references.referenceIngredient);
    }

    @Test
    void matchingDocumentedDensitiesAreAcceptedAtTheToleranceBoundary() {
        PreparedIngredient prepared = prepare("oil", 1.0, "fl oz");

        PreparedIngredient resolved = resolve(prepared,
                Map.of("ml", 1.0, "l", 1020.0), false, 0.5);

        assertWeight(resolved, 1.01 * 29.5735295625, false, false);
        assertNull(references.referenceIngredient);
    }

    @Test
    void disagreeingDocumentedDensitiesUseReferenceBeforeCategoryFallback() {
        references.weight = 32.0;
        PreparedIngredient prepared = prepare("oil", 2.0, "fl oz");
        PreparedIngredient resolved = resolve(prepared,
                Map.of("ml", 1.0, "l", 1021.0), false, 0.7);

        assertWeight(resolved, 32.0, false, false);
        assertEquals("oil", references.referenceIngredient.getName());
        assertEquals(2.0, references.referenceIngredient.getQuantity());
        assertEquals("fl oz", references.referenceIngredient.getUnit());
    }

    @Test
    void categoryDensityResolvesVolumeWhenReferenceIsMissing() {
        PreparedIngredient prepared = prepare("oil", 2.0, "tbsp");
        PreparedIngredient resolved = resolve(prepared, Map.of(), false, 0.8);

        assertWeight(resolved, 2.0 * 14.79 * 0.8, true, false);
        assertEquals("tbsp", references.referenceIngredient.getUnit());
    }

    @Test
    void categoryDensityCannotReplaceAnUndocumentedPackageWeight() {
        PreparedIngredient prepared = prepare("peas", 2.0, "packets");
        assertTrue(prepared.requiresNutrition());
        assertSame(prepared, resolve(prepared, Map.of(), false, 0.8));
        assertEquals("No documented packet weight for peas.",
                prepared.missingWeightNote());

        references.weight = 120.0;
        assertWeight(resolve(prepared, Map.of(), false, null), 120.0, true, true);
    }

    @Test
    void nonQuantitativeUnitsKeepTheExistingSeasoningAndSplashRules() {
        PreparedIngredient pinch = prepare("salt", null, "a pinch");
        assertEquals("tsp", pinch.getRequestedPortionUnit());
        assertTrue(pinch.requiresSeasoning());
        assertSame(pinch, resolve(pinch, Map.of("tsp", 8.0), false, null));
        assertWeight(resolve(pinch, Map.of("tsp", 8.0), true, null),
                0.5, true, true);
        assertWeight(resolve(prepare("salt", 2.0, "pinch"),
                Map.of("tsp", 8.0), true, null), 1.0, true, true);

        PreparedIngredient splash = prepare("oil", null, "splash");
        assertFalse(splash.requiresSeasoning());
        assertWeight(resolve(splash, Map.of("tsp", 4.0), false, null),
                4.0, true, true);
    }

    @Test
    void missingSelectedFoodDoesNotLookUpReferenceWeight() {
        references.weight = 50.0;
        PreparedIngredient prepared = prepare("milk", 1.0, "cup");

        assertSame(prepared, resolver.resolvePortionWeight(prepared, Optional.empty()));
        assertNull(references.referenceIngredient);
    }

    @ParameterizedTest
    @ValueSource(strings = {"g", "cup", "packet"})
    void missingQuantityIsReportedWithoutRequestingNutrition(String unit) {
        PreparedIngredient prepared = prepare("rice", null, unit);

        assertFalse(prepared.requiresNutrition());
        assertNull(prepared.getWeightInGrams());
        assertEquals("rice has an unknown quantity.", prepared.missingWeightNote());
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, Double.NaN, Double.POSITIVE_INFINITY})
    void invalidQuantitiesAndInvalidReferenceWeightsStayUnsupported(double grams) {
        assertThrows(IllegalArgumentException.class,
                () -> prepare("oil", grams, "ml"));
        references.weight = grams;
        PreparedIngredient prepared = prepare("oil", 1.0, "cup");

        assertSame(prepared, resolve(prepared, Map.of(), false, null));
        assertNull(prepared.getWeightInGrams());
        assertEquals("oil uses an unsupported weight unit.",
                prepared.missingWeightNote());
    }

    @Test
    void overflowingPortionWeightIsNotUsed() {
        PreparedIngredient prepared = prepare("milk", 2.0, "cup");

        assertSame(prepared, resolve(prepared,
                Map.of("cup", Double.MAX_VALUE), false, null));
        assertNull(prepared.getWeightInGrams());
        assertNull(references.referenceIngredient);
    }

    @ParameterizedTest
    @CsvSource({"6,Cook.,6", ",Serves 3.,3"})
    void servingDependentPortionUsesAnExplicitOrInferredCount(
            Integer explicit, String instruction, int portions) {
        Ingredient side = new Ingredient("bread", null, "to serve");
        Recipe recipe = new Recipe(RECIPE_ID, "Recipe", List.of(side),
                List.of(instruction), null, explicit);
        Integer known = new ServingResolver(id -> true)
                .resolve(recipe).getKnownServings();

        PreparedIngredient prepared = resolver.prepare(recipe.getId(), side, known);

        assertEquals(portions, references.servings);
        assertEquals(RECIPE_ID, references.recipeId);
        assertEquals("bread", prepared.getIngredient().getName());
        assertEquals("rye bread", prepared.getLookupName());
        assertEquals("g", prepared.getNormalizedUnit());
        assertWeight(prepared, portions * 10.0, true, true);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void defaultAndUnknownServingsCannotResolveServingDependentPortion(
            boolean imported) {
        Ingredient side = new Ingredient("bread", null, "to serve");
        Recipe recipe = new Recipe(RECIPE_ID, "Recipe", List.of(side),
                List.of("Cook."), null, null);
        Integer known = new ServingResolver(id -> imported)
                .resolve(recipe).getKnownServings();

        PreparedIngredient prepared = resolver.prepare(recipe.getId(), side, known);

        assertNull(references.servings);
        assertNull(prepared.getWeightInGrams());
        assertFalse(prepared.requiresNutrition());
    }

    private PreparedIngredient prepare(String name, Double quantity, String unit) {
        return resolver.prepare(RECIPE_ID, new Ingredient(name, quantity, unit), null);
    }

    private PreparedIngredient resolve(
            PreparedIngredient prepared, Map<String, Double> portions,
            boolean seasoning, Double density) {
        IngredientNutritionData nutrition = new IngredientNutritionData(
                100.0, 10.0, 20.0, 5.0, false, null, portions, seasoning, density);
        return resolver.resolvePortionWeight(prepared, Optional.of(nutrition));
    }

    private static void assertWeight(
            PreparedIngredient prepared, double grams, boolean estimated,
            boolean assumedPortion) {
        assertEquals(grams, prepared.getWeightInGrams(), TOLERANCE);
        assertEquals(estimated, prepared.isEstimatedWeight());
        assertEquals(assumedPortion, prepared.isAssumedPortionResolved());
    }

    private static final class ReferenceWeights implements IngredientWeightLookup {
        private Double weight;
        private Ingredient referenceIngredient;
        private String recipeId;
        private Ingredient recipeIngredient;
        private Integer servings;

        @Override
        public Optional<Double> estimateWeightInGrams(
                Ingredient ingredient, Optional<String> selectedFoodIdentity) {
            referenceIngredient = ingredient;
            return Optional.ofNullable(weight);
        }

        @Override
        public Optional<Ingredient> findRecipePortion(
                String id, Ingredient ingredient, Integer knownServings) {
            recipeId = id;
            recipeIngredient = ingredient;
            servings = knownServings;
            return "to serve".equals(ingredient.getUnit()) && knownServings != null
                    ? Optional.of(new Ingredient("rye bread", knownServings * 10.0, "g"))
                    : Optional.empty();
        }
    }
}
