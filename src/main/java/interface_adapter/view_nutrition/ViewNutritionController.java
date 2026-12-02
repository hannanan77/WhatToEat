package interface_adapter.view_nutrition;

import java.util.Objects;
import java.util.concurrent.Future;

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
    /** Schedules work and delivers a failure notification on the UI thread. */
    private final BackgroundTaskRunner taskRunner;
    /** Current task handle, used only to request cancellation. */
    private Future<?> currentTask;
    private Recipe prefetchedRecipe;
    private boolean dialogRequestActive;

    /**
     * Creates a controller with an injected background runner.
     * @param viewNutritionInteractor nutrition use-case input boundary
     * @param viewModel current nutrition display state
     * @param backgroundRunner background work and failure dispatcher
     */
    public ViewNutritionController(
            final ViewNutritionInputBoundary viewNutritionInteractor,
            final ViewNutritionViewModel viewModel,
            final BackgroundTaskRunner backgroundRunner) {
        this.viewNutritionInteractor = Objects.requireNonNull(viewNutritionInteractor);
        this.viewModel = Objects.requireNonNull(viewModel);
        this.taskRunner = Objects.requireNonNull(backgroundRunner);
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
        cancelTask();

        currentTask = taskRunner.submit(
                () -> viewNutritionInteractor.execute(inputData),
                () -> viewModel.setError(requestId,
                        "Nutrition information could not be retrieved."));
    }

    /** Stops waiting and invalidates results for the closed dialog. */
    public synchronized void cancelCurrentRequest() {
        prefetchedRecipe = null;
        dialogRequestActive = false;
        viewModel.invalidateRequest(++requestSequence);
        cancelTask();
    }

    private void cancelTask() {
        if (currentTask != null) {
            currentTask.cancel(true);
            currentTask = null;
        }
    }

    /** Executes a Nutrition request outside the UI thread. */
    @FunctionalInterface
    public interface BackgroundTaskRunner {

        /**
         * Schedules work, reporting uncaught failures on the UI thread.
         * @param task background work
         * @param onFailure callback for a failed task that was not cancelled
         * @return handle for requesting cancellation
         */
        Future<?> submit(Runnable task, Runnable onFailure);
    }
}
