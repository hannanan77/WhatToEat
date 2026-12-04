package interface_adapter.recipe_library;

import java.util.function.Consumer;

import javax.swing.SwingUtilities;

import use_case.recipe_library.DeleteRecipeOutputBoundary;
import use_case.recipe_library.DeleteRecipeOutputData;

public class DeleteRecipePresenter implements DeleteRecipeOutputBoundary {

    private final RecipeBrowserViewModel viewModel;
    private final Consumer<Runnable> refreshCollection;

    public DeleteRecipePresenter(RecipeBrowserViewModel viewModel,
                                 Consumer<Runnable> refreshCollection) {
        this.viewModel = viewModel;
        this.refreshCollection = refreshCollection;
    }

    @Override
    public void prepareSuccessView(DeleteRecipeOutputData outputData) {
        runOnSwingThread(() -> refreshCollection.accept(() -> { }));
    }

    @Override
    public void prepareFailView(String errorMessage) {
        runOnSwingThread(() -> {
            restoreDisplayedRecipes(errorMessage);
            refreshCollection.accept(() -> viewModel.setStatus(errorMessage));
        });
    }

    private void restoreDisplayedRecipes(String errorMessage) {
        viewModel.setRecipes(viewModel.getRecipes(), errorMessage);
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
