package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void failureReloadsTheCollectionThenShowsTheError() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicBoolean refreshed = new AtomicBoolean();
        AtomicReference<String> statusAfterReload = new AtomicReference<>();

        new DeleteRecipePresenter(viewModel, onLoaded -> {
            refreshed.set(true);
            viewModel.setStatus("Loading your collection...");
            onLoaded.run();
            statusAfterReload.set(viewModel.getStatus());
        }).prepareFailView("Could not delete the recipe.");

        flushSwingUpdates();

        assertTrue(refreshed.get());
        assertEquals("Could not delete the recipe.", statusAfterReload.get());
        assertEquals("Could not delete the recipe.", viewModel.getStatus());
    }

    private static void flushSwingUpdates() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }
}
