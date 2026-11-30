package interface_adapter.view_nutrition;

import java.util.Objects;
import java.util.concurrent.ExecutionException;

import javax.swing.SwingWorker;

import entity.Recipe;
import use_case.view_nutrition.ViewNutritionInputBoundary;
import use_case.view_nutrition.ViewNutritionInputData;

/**
 * Controller for requesting nutrition for the selected recipe.
 */
public class ViewNutritionController {

    private final ViewNutritionInputBoundary viewNutritionInteractor;
    private final ViewNutritionViewModel viewModel;
    private long requestSequence;
    private SwingWorker<Void, Void> currentWorker;
    private Recipe prefetchedRecipe;
    private boolean dialogRequestActive;

    public ViewNutritionController(ViewNutritionInputBoundary viewNutritionInteractor,
                                   ViewNutritionViewModel viewModel) {
        this.viewNutritionInteractor = Objects.requireNonNull(viewNutritionInteractor);
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    /** Starts the lookup for the resolved recipe while its details are open. */
    public synchronized void prefetch(Recipe selectedRecipe) {
        if (dialogRequestActive || selectedRecipe == prefetchedRecipe) {
            return;
        }
        if (selectedRecipe == null) {
            cancelCurrentRequest();
        }
        else {
            prefetchedRecipe = selectedRecipe;
            startRequest(selectedRecipe);
        }
    }

    public synchronized void execute(Recipe selectedRecipe) {
        dialogRequestActive = true;
        final boolean reusePrefetch = selectedRecipe != null
                && selectedRecipe == prefetchedRecipe && !viewModel.isError();
        prefetchedRecipe = null;
        if (reusePrefetch) {
            viewModel.notifyStateChanged();
        }
        else {
            startRequest(selectedRecipe);
        }
    }

    private void startRequest(Recipe selectedRecipe) {
        final long requestId = ++requestSequence;
        final ViewNutritionInputData inputData =
                new ViewNutritionInputData(requestId, selectedRecipe);
        final String recipeName = selectedRecipe == null
                ? "No recipe selected" : selectedRecipe.getName();
        final Integer servings = selectedRecipe == null
                ? null : selectedRecipe.getServings();
        viewModel.setLoading(requestId, recipeName, servings);
        cancelWorker();

        // USDA requests run away from the Swing event thread.
        currentWorker = new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                viewNutritionInteractor.execute(inputData);
                return null;
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    get();
                }
                catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
                catch (ExecutionException exception) {
                    viewModel.setError(requestId, "Nutrition information could not be retrieved.");
                }
            }
        };
        currentWorker.execute();
    }

    /** Stops waiting and invalidates results for the closed dialog. */
    public synchronized void cancelCurrentRequest() {
        prefetchedRecipe = null;
        dialogRequestActive = false;
        viewModel.invalidateRequest(++requestSequence);
        cancelWorker();
    }

    private void cancelWorker() {
        if (currentWorker != null) {
            currentWorker.cancel(true);
            currentWorker = null;
        }
    }
}
