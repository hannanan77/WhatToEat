package interface_adapter.recipe_library;

import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;
import use_case.recipe_library.DeleteRecipeInputBoundary;
import use_case.recipe_library.DeleteRecipeInputData;

/**
 * Starts deletion of one saved recipe off the Swing thread.
 */
public class DeleteRecipeController {

    private final DeleteRecipeInputBoundary interactor;
    private final RecipeBrowserViewModel viewModel;
    private final Consumer<Runnable> refreshCollection;

    /**
     * Creates a controller for deleting a saved recipe.
     *
     * @param interactor deletion use case
     * @param viewModel state restored when deletion fails
     * @param refreshCollection reloads the collection after the worker finishes
     */
    public DeleteRecipeController(DeleteRecipeInputBoundary interactor,
                                  RecipeBrowserViewModel viewModel,
                                  Consumer<Runnable> refreshCollection) {
        this.interactor = interactor;
        this.viewModel = viewModel;
        this.refreshCollection = refreshCollection;
    }

    /**
     * Deletes the recipe and reloads the collection when the worker finishes.
     *
     * @param recipeId saved recipe id
     */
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
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    restoreThenRefresh("Recipe deletion was interrupted.");
                } catch (ExecutionException exception) {
                    restoreThenRefresh("Could not delete the recipe.");
                }
            }
        }.execute();
    }

    private void restoreThenRefresh(String errorMessage) {
        viewModel.setRecipes(viewModel.getRecipes(), errorMessage);
        refreshCollection.accept(() -> viewModel.setStatus(errorMessage));
    }
}
