package use_case.view_nutrition;

import java.util.List;

import entity.Ingredient;
import entity.Recipe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.ServingResolver.Resolution;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServingResolverTest {

    private static final String IMPORTED = "imported-recipe";
    private static final String MANUAL = "manual-recipe";
    private static final List<Ingredient> INGREDIENTS =
            List.of(new Ingredient("rice", 100.0, "g"));
    private static final ServingResolver RESOLVER =
            new ServingResolver(IMPORTED::equals);

    @ParameterizedTest
    @ValueSource(ints = {1, 4, 80})
    void explicitCountWinsOverTextAndImportDefault(int count) {
        Resolution result = resolveWithoutSourceLookup(
                recipe(IMPORTED, count, "Serves 6."));

        assertResolution(result, count, ServingProvenance.GIVEN, count);
        assertTrue(result.hasValidServings());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SERVES: 6.", "Makes 6 servings.",
            "Yield: 6 portions.", "Divide between 6 plates.",
            "Divide among 6 bowls."})
    void supportedInstructionWinsOverImportDefault(String instruction) {
        Resolution result = resolveWithoutSourceLookup(
                recipe(IMPORTED, null, instruction));

        assertResolution(result, 6, ServingProvenance.ESTIMATED, 6);
        assertTrue(result.hasValidServings());
    }

    @Test
    void inferenceAcceptsTheInclusiveLimitsAndRepeatedCounts() {
        assertResolution(RESOLVER.resolve(recipe(MANUAL, null,
                        "Serves 1. Serves 1.", "Yield: 1 portion.")),
                1, ServingProvenance.ESTIMATED, 1);
        assertResolution(RESOLVER.resolve(recipe(MANUAL, null,
                        "Serves 50.", "Makes 50 portions.")),
                50, ServingProvenance.ESTIMATED, 50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Serves 0.", "Serves 51.", "Serves 100.",
            "Serves 4 to 6.", "Serves 4-6.", "Serves 4–6.", "Serves 4—6.",
            "Yield: 4 cookies.", "Cook 4 minutes."})
    void invalidOrUnsupportedTextLeavesManualCountUnknown(String instruction) {
        Resolution result = RESOLVER.resolve(recipe(MANUAL, null, instruction));

        assertResolution(result, null, ServingProvenance.UNKNOWN, null);
        assertFalse(result.hasValidServings());
    }

    @Test
    void conflictingCountsFallBackAccordingToTheSource() {
        String[] instructions = {"Serves 3.", "Makes 5 portions."};
        assertResolution(RESOLVER.resolve(recipe(MANUAL, null, instructions)),
                null, ServingProvenance.UNKNOWN, null);
        assertResolution(RESOLVER.resolve(recipe(IMPORTED, null, instructions)),
                4, ServingProvenance.DEFAULTED, null);
    }

    @Test
    void importedDefaultSupportsTheSummaryOnly() {
        Resolution result = RESOLVER.resolve(recipe(IMPORTED, null, "Cook."));

        assertResolution(result, 4, ServingProvenance.DEFAULTED, null);
        assertTrue(result.hasValidServings());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void nonPositiveExplicitCountsAreInvalid(int count) {
        assertThrows(IllegalArgumentException.class,
                () -> recipe(IMPORTED, count, "Cook."));
        // Exercise the per-serving guard if a caller overrides the Recipe getter.
        Recipe invalidRecipe = new Recipe(IMPORTED, "Rice", INGREDIENTS,
                List.of("Cook."), null, null) {
            @Override
            public Integer getServings() {
                return count;
            }
        };

        Resolution result = resolveWithoutSourceLookup(invalidRecipe);
        assertEquals(ServingProvenance.GIVEN, result.getProvenance());
        assertFalse(result.hasValidServings());
    }

    private static Resolution resolveWithoutSourceLookup(Recipe recipe) {
        return new ServingResolver(id -> {
            throw new AssertionError("Source should only be checked as a fallback");
        }).resolve(recipe);
    }

    private static void assertResolution(Resolution actual, Integer count,
                                         ServingProvenance provenance, Integer known) {
        assertEquals(count, actual.getServings());
        assertEquals(provenance, actual.getProvenance());
        assertEquals(known, actual.getKnownServings());
    }

    private static Recipe recipe(String id, Integer count, String... instructions) {
        return new Recipe(id, "Rice", INGREDIENTS, List.of(instructions), null, count);
    }
}
