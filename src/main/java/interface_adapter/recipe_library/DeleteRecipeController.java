package interface_adapter.recipe_library;

import java.util.concurrent.ExecutionException;

import javax.swing.SwingWorker;

import use_case.recipe_library.DeleteRecipeInputBoundary;
import use_case.recipe_library.DeleteRecipeInputData;

public class DeleteRecipeController {

    private final DeleteRecipeInputBoundary interactor;
    private final RecipeBrowserViewModel viewModel;

    public DeleteRecipeController(DeleteRecipeInputBoundary interactor,
                                  RecipeBrowserViewModel viewModel) {
        this.interactor = interactor;
        this.viewModel = viewModel;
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
                    viewModel.setStatus("Recipe deletion was interrupted.");
                }
                catch (ExecutionException exception) {
                    viewModel.setStatus("Could not delete the recipe.");
                }
            }
        }.execute();
    }
}
