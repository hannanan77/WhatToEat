package interface_adapter.recipe_library;

import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import javax.swing.SwingWorker;

import use_case.recipe_library.DeleteRecipeInputBoundary;
import use_case.recipe_library.DeleteRecipeInputData;

public class DeleteRecipeController {

    private final DeleteRecipeInputBoundary interactor;
    private final RecipeBrowserViewModel viewModel;
    private final Consumer<Runnable> refreshCollection;

    public DeleteRecipeController(DeleteRecipeInputBoundary interactor,
                                  RecipeBrowserViewModel viewModel,
                                  Consumer<Runnable> refreshCollection) {
        this.interactor = interactor;
        this.viewModel = viewModel;
        this.refreshCollection = refreshCollection;
    }

    public void execute(String recipeId) {
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                interactor.execute(new DeleteRecipeInputData(recipeId));
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                }
                catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    refreshCollection.accept(
                            () -> viewModel.setStatus("Recipe deletion was interrupted."));
                }
                catch (ExecutionException exception) {
                    refreshCollection.accept(
                            () -> viewModel.setStatus("Could not delete the recipe."));
                }
            }
        }.execute();
    }
}
