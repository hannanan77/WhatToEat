package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class RecipeBrowserViewModelTest {

    @Test
    void publishingRecipesNotifiesListenersAndCopiesTheList() {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicInteger updates = new AtomicInteger();
        viewModel.addPropertyChangeListener(event -> updates.incrementAndGet());
        List<RecipeDisplayData> recipes = new ArrayList<>();
        recipes.add(recipe("oats", "Morning oats"));

        viewModel.setRecipes(recipes, "1 saved recipe.");
        recipes.clear();

        assertEquals(1, updates.get());
        assertEquals("1 saved recipe.", viewModel.getStatus());
        assertEquals(List.of("Morning oats"),
                List.of(viewModel.getRecipes().get(0).getName()));
        assertThrows(UnsupportedOperationException.class,
                () -> viewModel.getRecipes().add(recipe("soup", "Soup")));
        assertTrue(updates.get() >= 1);

        viewModel.setStatus("Importing recipe...");
        assertEquals("Importing recipe...", viewModel.getStatus());
        assertEquals(2, updates.get());
    }

    private static RecipeDisplayData recipe(String id, String name) {
        return new RecipeDisplayData(id, name, "Breakfast", 2, null,
                List.of("80 g oats"), List.of("Simmer until soft"));
    }
}
