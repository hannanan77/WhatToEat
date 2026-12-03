package interface_adapter.recipe_library;

import javax.swing.SwingUtilities;

import use_case.recipe_library.DeleteRecipeOutputBoundary;
import use_case.recipe_library.DeleteRecipeOutputData;

public class DeleteRecipePresenter implements DeleteRecipeOutputBoundary {

    private final RecipeBrowserViewModel viewModel;
    private final Runnable refreshCollection;

    public DeleteRecipePresenter(RecipeBrowserViewModel viewModel, Runnable refreshCollection) {
        this.viewModel = viewModel;
        this.refreshCollection = refreshCollection;
    }

    @Override
    public void prepareSuccessView(DeleteRecipeOutputData outputData) {
        runOnSwingThread(refreshCollection);
    }

    @Override
    public void prepareFailView(String errorMessage) {
        runOnSwingThread(() -> viewModel.setStatus(errorMessage));
    }

    private void runOnSwingThread(Runnable update) {
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        }
        else {
            SwingUtilities.invokeLater(update);
        }
    }
}
