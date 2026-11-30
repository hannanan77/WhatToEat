package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class RecipeDisplayDataTest {

    @Test
    void keepsDisplayLinesIndependentOfTheCaller() {
        List<String> ingredients = new ArrayList<>();
        ingredients.add("  Flour  ");
        ingredients.add(" ");
        ingredients.add(null);
        RecipeDisplayData recipe = new RecipeDisplayData(
                " bread ", " Brown bread ", "  ", null, "  ",
                ingredients, null);

        ingredients.add("Salt");

        assertEquals("bread", recipe.getId());
        assertEquals("Brown bread", recipe.getName());
        assertNull(recipe.getCategory());
        assertNull(recipe.getServings());
        assertNull(recipe.getImageUrl());
        assertEquals(List.of("Flour"), recipe.getIngredients());
        assertEquals(List.of(), recipe.getInstructions());
        assertThrows(UnsupportedOperationException.class,
                () -> recipe.getIngredients().add("Salt"));
    }

    @Test
    void rejectsAMissingIdentityOrName() {
        assertThrows(IllegalArgumentException.class,
                () -> new RecipeDisplayData(" ", "Soup", null, null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new RecipeDisplayData("soup", " ", null, null, null, null, null));
    }

    @Test
    void importableRequiresAnExternalMealId() {
        RecipeDisplayData missingId = new RecipeDisplayData(
                "penne", "Penne", "Vegetarian", null, "https://example.com/penne.jpg",
                List.of("1 pound penne"), List.of("Boil the pasta."),
                "TheMealDB", "  ", true);
        assertNull(missingId.getExternalId());
        assertEquals(false, missingId.isImportable());

        RecipeDisplayData importable = new RecipeDisplayData(
                "penne", "Penne", "Vegetarian", 2, "https://example.com/penne.jpg",
                List.of("1 pound penne"), List.of("Boil the pasta."),
                "TheMealDB", "52771", true);
        assertEquals("TheMealDB", importable.getAttribution());
        assertEquals("52771", importable.getExternalId());
        assertEquals(true, importable.isImportable());

        RecipeDisplayData saved = new RecipeDisplayData(
                "penne", "Penne", "Vegetarian", 2, "https://example.com/penne.jpg",
                List.of("1 pound penne"), List.of("Boil the pasta."),
                "TheMealDB", "52771", false);
        assertEquals(false, saved.isImportable());
        assertEquals(2, importable.getServings());
        assertEquals("https://example.com/penne.jpg", importable.getImageUrl());
        assertEquals(List.of("Boil the pasta."), importable.getInstructions());
    }
}
