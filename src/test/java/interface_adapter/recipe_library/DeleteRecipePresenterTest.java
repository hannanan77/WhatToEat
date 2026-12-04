package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import use_case.recipe_library.DeleteRecipeOutputData;

class DeleteRecipePresenterTest {

    @Test
    void successRefreshesTheCollectionWithoutChangingStatus() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        viewModel.setStatus("unchanged");
        AtomicBoolean refreshed = new AtomicBoolean();

        new DeleteRecipePresenter(viewModel, onLoaded -> {
            refreshed.set(true);
            onLoaded.run();
        }).prepareSuccessView(new DeleteRecipeOutputData("oats"));

        flushSwingUpdates();

        assertTrue(refreshed.get());
        assertEquals("unchanged", viewModel.getStatus());
    }

    @Test
    void updatesRunImmediatelyOnTheEventDispatchThread() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicBoolean refreshed = new AtomicBoolean();
        DeleteRecipePresenter presenter = new DeleteRecipePresenter(viewModel, onLoaded -> {
            refreshed.set(true);
            onLoaded.run();
        });
        SwingUtilities.invokeAndWait(() -> presenter.prepareSuccessView(new DeleteRecipeOutputData("oats")));
        SwingUtilities.invokeAndWait(() -> presenter.prepareFailView("Could not delete the recipe."));
        assertTrue(refreshed.get());
        assertEquals("Could not delete the recipe.", viewModel.getStatus());
    }

    @Test
    void failureRestoresTheSnapshotWhenReloadAlsoFails() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        RecipeDisplayData oats = savedOats();
        viewModel.setRecipes(List.of(oats), "1 saved recipe.");
        AtomicBoolean refreshed = new AtomicBoolean();
        AtomicReference<String> statusAfterReload = new AtomicReference<>();

        new DeleteRecipePresenter(viewModel, onLoaded -> {
            refreshed.set(true);
            viewModel.setStatus("Could not load the collection.");
            onLoaded.run();
            statusAfterReload.set(viewModel.getStatus());
        }).prepareFailView("Could not delete the recipe.");

        flushSwingUpdates();

        assertTrue(refreshed.get());
        assertEquals(1, viewModel.getRecipes().size());
        assertEquals("oats", viewModel.getRecipes().get(0).getId());
        assertEquals("Could not delete the recipe.", statusAfterReload.get());
        assertEquals("Could not delete the recipe.", viewModel.getStatus());
    }

    @Test
    void failureKeepsTheSnapshotUntilASuccessfulReload() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        viewModel.setRecipes(List.of(savedOats()), "1 saved recipe.");
        RecipeDisplayData salad = new RecipeDisplayData(
                "salad", "Herb salad", "Lunch", 2, null,
                List.of("Herbs"), List.of("Toss"));

        new DeleteRecipePresenter(viewModel, onLoaded -> {
            viewModel.setRecipes(List.of(salad), "1 saved recipe.");
            onLoaded.run();
        }).prepareFailView("Could not delete the recipe.");

        flushSwingUpdates();

        assertEquals("salad", viewModel.getRecipes().get(0).getId());
        assertEquals("Could not delete the recipe.", viewModel.getStatus());
    }

    private static RecipeDisplayData savedOats() {
        return new RecipeDisplayData(
                "oats", "Morning oats", "Breakfast", 1, null,
                List.of("Oats"), List.of("Cook"));
    }

    private static void flushSwingUpdates() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }
}
