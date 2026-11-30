package use_case.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;

class OnlineRecipeTest {

    @Test
    void importedIdsAndEntityConversionKeepTheMealDetails() {
        OnlineRecipe recipe = new OnlineRecipe(
                "52771",
                "Spicy Arrabiata Penne",
                "Vegetarian",
                "https://example.com/penne.jpg",
                List.of(new Ingredient("penne", 1.0, "pound")),
                List.of("Boil the pasta."));
        OnlineRecipeMatch match = new OnlineRecipeMatch(recipe, false);

        assertEquals(recipe, match.getRecipe());
        assertFalse(match.isAlreadyImported());
        assertEquals("52771", recipe.getMealId());
        assertEquals("Spicy Arrabiata Penne", recipe.getName());
        assertEquals("Vegetarian", recipe.getCategory());
        assertEquals("https://example.com/penne.jpg", recipe.getRemoteImageUrl());
        assertEquals("penne", recipe.getIngredients().get(0).getName());
        assertEquals(List.of("Boil the pasta."), recipe.getInstructions());
        assertEquals("themealdb-52771", recipe.recipeId());
        assertEquals("themealdb-52771", OnlineRecipe.idForMeal("52771"));
        assertTrue(OnlineRecipe.isImportedRecipeId("themealdb-52771"));
        assertFalse(OnlineRecipe.isImportedRecipeId(null));
        assertFalse(OnlineRecipe.isImportedRecipeId("local-1"));
        assertEquals("TheMealDB", OnlineRecipe.SOURCE_NAME);

        Recipe entity = recipe.toRecipe(recipe.getRemoteImageUrl());
        assertEquals("themealdb-52771", entity.getId());
        assertNull(entity.getServings());
        assertEquals("https://example.com/penne.jpg", entity.getImageUrl());
    }
}
