package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import use_case.recipe_library.DeleteRecipeOutputData;

class DeleteRecipePresenterTest {

    @Test
    void successRefreshesTheCollectionWithoutChangingStatus() {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        viewModel.setStatus("unchanged");
        AtomicBoolean refreshed = new AtomicBoolean();

        new DeleteRecipePresenter(viewModel, () -> refreshed.set(true))
                .prepareSuccessView(new DeleteRecipeOutputData("oats"));

        assertTrue(refreshed.get());
        assertEquals("unchanged", viewModel.getStatus());
    }

    @Test
    void failureUpdatesStatusOnly() {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicBoolean refreshed = new AtomicBoolean();

        new DeleteRecipePresenter(viewModel, () -> refreshed.set(true))
                .prepareFailView("Could not delete the recipe.");

        assertEquals("Could not delete the recipe.", viewModel.getStatus());
        assertTrue(!refreshed.get());
    }
}
