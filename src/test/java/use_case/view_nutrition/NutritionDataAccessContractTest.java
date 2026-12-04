package use_case.view_nutrition;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import entity.Ingredient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NutritionDataAccessContractTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void defaultLookupsPreserveTheMatchedFoodAndItsClassification(boolean seasoning) {
        IngredientNutritionData matched = new IngredientNutritionData(
                20.0, null, 2.0, 0.0, false, null,
                Map.of(), seasoning).withLookupDetails(
                Map.of("tsp", 4.0), null, "provider:pepper");
        NutritionDataAccessInterface lookup = name -> {
            assertEquals("pepper", name);
            return Optional.of(matched);
        };

        assertSame(matched, lookup.findNutritionWithPortions(
                "pepper", Set.of("tbsp")).orElseThrow());
        IngredientNutritionData fallback = lookup.findSeasoningWithPortions(
                "pepper", Set.of("tsp")).orElseThrow();
        assertSame(matched, fallback);
        assertEquals(seasoning, fallback.isSeasoning());
        assertEquals(Optional.of("provider:pepper"), fallback.getSelectedFoodIdentity());
        assertEquals(4.0, fallback.getPortionWeightG("tsp").orElseThrow());
        assertTrue(fallback.getPortionWeightG("tbsp").isEmpty());
    }

    @Test
    void seasoningFallbackForwardsTheRequestedUnits() {
        NutritionDataAccessInterface lookup = new NutritionDataAccessInterface() {
            @Override
            public Optional<IngredientNutritionData> findNutrition(String name) {
                throw new AssertionError("The portion lookup should handle the call");
            }

            @Override
            public Optional<IngredientNutritionData> findNutritionWithPortions(
                    String name, Set<String> units) {
                assertEquals("pepper", name);
                assertEquals(Set.of("tsp", "tbsp"), units);
                return Optional.empty();
            }
        };

        assertTrue(lookup.findSeasoningWithPortions("pepper", Set.of("tsp", "tbsp"))
                .isEmpty());
    }

    @Test
    void missingFoodAndLookupFailureRemainDistinctThroughTheDefaults() {
        NutritionDataAccessInterface missing = name -> Optional.empty();
        assertTrue(missing.findNutritionWithPortions("pepper", Set.of()).isEmpty());
        assertTrue(missing.findSeasoningWithPortions("pepper", Set.of("tsp")).isEmpty());

        IllegalStateException failure = new IllegalStateException("Service unavailable");
        NutritionDataAccessInterface failing = name -> {
            throw failure;
        };
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> failing.findNutritionWithPortions("pepper", Set.of())));
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> failing.findSeasoningWithPortions("pepper", Set.of("tsp"))));
    }

    @Test
    void absentWeightReferencesReturnEmptyWithoutANutritionProvider() {
        IngredientWeightLookup references = new IngredientWeightLookup() { };
        Ingredient pepper = new Ingredient("pepper", 2.0, "tsp");

        assertTrue(references.estimateWeightInGrams(pepper, Optional.empty()).isEmpty());
        assertTrue(references.findRecipePortion("recipe-id", pepper, null).isEmpty());
    }
}
