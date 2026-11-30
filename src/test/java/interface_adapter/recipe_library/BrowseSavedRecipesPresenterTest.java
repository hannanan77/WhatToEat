package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.BrowseSavedRecipesOutputData;
import use_case.recipe_library.RecipeLibraryRecord;

class BrowseSavedRecipesPresenterTest {

    @Test
    void savedRecipeBecomesDisplayTextAndAReadFailureKeepsAStatus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            BrowseSavedRecipesPresenter presenter = new BrowseSavedRecipesPresenter(viewModel);
            presenter.prepareSuccessView(new BrowseSavedRecipesOutputData(List.of(
                    record("oats", "Morning oats"))));

            assertEquals("1 saved recipe.", viewModel.getStatus());
            assertEquals("Morning oats", viewModel.getRecipes().get(0).getName());
            assertEquals("Breakfast", viewModel.getRecipes().get(0).getCategory());
            assertTrue(viewModel.getRecipes().get(0).getIngredients().get(0).contains("oats"));

            presenter.prepareFailView("Saved recipes could not be read.");
            assertEquals("Saved recipes could not be read.", viewModel.getStatus());
        });
    }

    @Test
    void emptyAndPluralCollectionsHaveMatchingStatus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            BrowseSavedRecipesPresenter presenter = new BrowseSavedRecipesPresenter(viewModel);

            presenter.prepareSuccessView(new BrowseSavedRecipesOutputData(List.of()));
            assertEquals("Your collection is empty. Search TheMealDB to import a recipe.",
                    viewModel.getStatus());

            presenter.prepareSuccessView(new BrowseSavedRecipesOutputData(List.of(
                    record("oats", "Morning oats"),
                    record("soup", "Vegetable soup"))));
            assertEquals("2 saved recipes.", viewModel.getStatus());
        });
    }

    @Test
    void updatesArePublishedWhenTheCallerIsOffTheEventThread() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        BrowseSavedRecipesPresenter presenter = new BrowseSavedRecipesPresenter(viewModel);

        presenter.prepareSuccessView(new BrowseSavedRecipesOutputData(List.of(
                record("oats", "Morning oats"))));
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("1 saved recipe.", viewModel.getStatus());

        presenter.prepareFailView("Saved recipes could not be read.");
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Saved recipes could not be read.", viewModel.getStatus());
    }

    private static RecipeLibraryRecord record(String id, String name) {
        Recipe recipe = new Recipe(id, name,
                List.of(new Ingredient("oats", 80.0, "g")),
                List.of("Simmer until soft"),
                null,
                2);
        return new RecipeLibraryRecord(recipe, "Breakfast", null, null, null);
    }
}
