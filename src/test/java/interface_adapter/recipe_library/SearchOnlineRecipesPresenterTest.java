package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import use_case.recipe_library.OnlineRecipe;
import use_case.recipe_library.OnlineRecipeMatch;
import use_case.recipe_library.SearchOnlineRecipesOutputData;

class SearchOnlineRecipesPresenterTest {

    @Test
    void anImportedMatchIsShownButCannotBeImportedAgain() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            SearchOnlineRecipesPresenter presenter = new SearchOnlineRecipesPresenter(viewModel);
            presenter.prepareSuccessView(new SearchOnlineRecipesOutputData(
                    "arrabiata", List.of(new OnlineRecipeMatch(penne(), true))));

            RecipeDisplayData shown = viewModel.getRecipes().get(0);
            assertEquals("Spicy Arrabiata Penne", shown.getName());
            assertFalse(shown.isImportable());
            assertTrue(shown.getAttribution().contains("Already in your collection."));
            assertEquals("1 online recipe found. Nothing has been saved yet.", viewModel.getStatus());
        });
    }

    @Test
    void aNewMatchCanBeImportedAndEmptyOrPluralResultsHaveMatchingStatus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            SearchOnlineRecipesPresenter presenter = new SearchOnlineRecipesPresenter(viewModel);

            presenter.prepareSuccessView(new SearchOnlineRecipesOutputData(
                    "penne", List.of(new OnlineRecipeMatch(penne(), false))));
            RecipeDisplayData shown = viewModel.getRecipes().get(0);
            assertTrue(shown.isImportable());
            assertEquals("52771", shown.getExternalId());
            assertEquals(OnlineRecipe.ATTRIBUTION, shown.getAttribution());

            presenter.prepareSuccessView(new SearchOnlineRecipesOutputData("missing", List.of()));
            assertEquals("No recipes found for \"missing\".", viewModel.getStatus());

            presenter.prepareSuccessView(new SearchOnlineRecipesOutputData(
                    "pasta",
                    List.of(new OnlineRecipeMatch(penne(), false),
                            new OnlineRecipeMatch(soup(), false))));
            assertEquals("2 online recipes found. Nothing has been saved yet.",
                    viewModel.getStatus());

            presenter.prepareFailView("TheMealDB could not be reached.");
            assertEquals("TheMealDB could not be reached.", viewModel.getStatus());
            assertEquals(2, viewModel.getRecipes().size());
        });
    }

    @Test
    void anOlderRequestDoesNotReplaceANewerResult() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        SearchOnlineRecipesPresenter presenter = new SearchOnlineRecipesPresenter(viewModel);
        int stale = presenter.startRequest();
        presenter.startRequest();

        presenter.runRequest(stale, () -> presenter.prepareSuccessView(
                new SearchOnlineRecipesOutputData("stale", List.of())));
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Your collection is empty.", viewModel.getStatus());

        presenter.prepareFailView("offline");
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("offline", viewModel.getStatus());
    }

    private static OnlineRecipe penne() {
        return new OnlineRecipe(
                "52771",
                "Spicy Arrabiata Penne",
                "Vegetarian",
                "https://example.com/penne.jpg",
                List.of(new Ingredient("penne", 1.0, "pound")),
                List.of("Boil the pasta."));
    }

    private static OnlineRecipe soup() {
        return new OnlineRecipe(
                "52804",
                "Vegetable soup",
                "Vegetarian",
                "https://example.com/soup.jpg",
                List.of(new Ingredient("broth", 500.0, "ml")),
                List.of("Simmer the broth."));
    }
}
