package interface_adapter.view_nutrition;

import entity.Ingredient;
import entity.Recipe;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Future;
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
    /** Latest resolved recipe snapshot used by the current request. */
    private Recipe requestedRecipe;
    private boolean dialogRequestActive;

    /**
     * Creates a controller with an injected background runner.
     *
     * @param viewNutritionInteractor nutrition use-case input boundary
     * @param viewModel current nutrition display state
     * @param backgroundRunner background work and failure dispatcher
     * @throws NullPointerException if any dependency is null
     */
    public ViewNutritionController(
            final ViewNutritionInputBoundary viewNutritionInteractor,
            final ViewNutritionViewModel viewModel,
            final BackgroundTaskRunner backgroundRunner) {
        this.viewNutritionInteractor = Objects.requireNonNull(viewNutritionInteractor);
        this.viewModel = Objects.requireNonNull(viewModel);
        this.taskRunner = Objects.requireNonNull(backgroundRunner);
    }

    /**
     * Starts the lookup for the resolved recipe while its details are open.
     *
     * @param selectedRecipe resolved recipe to prefetch, or null to cancel prefetch
     */
    public synchronized void prefetch(Recipe selectedRecipe) {
        if (!dialogRequestActive && !hasSameRecipe(selectedRecipe)) {
            if (selectedRecipe == null) {
                cancelCurrentRequest();
            } else {
                startRequest(selectedRecipe);
            }
        }
    }

    /**
     * Invalidates prefetch when the user moves to a different selection.
     * A reselected recipe is checked once its new snapshot is resolved.
     *
     * @param selectedId selected card ID, or null if the selection was cleared
     */
    public synchronized void selectionChanged(final String selectedId) {
        if (!dialogRequestActive && requestedRecipe != null
                && !requestedRecipe.getId().equals(selectedId)) {
            cancelCurrentRequest();
        }
    }

    /**
     * Opens nutrition for the selection, reusing an active prefetch when possible.
     *
     * @param selectedRecipe resolved recipe to display, or null if unavailable
     */
    public synchronized void execute(Recipe selectedRecipe) {
        final boolean reuse = !dialogRequestActive && selectedRecipe != null
                && hasSameRecipe(selectedRecipe) && !viewModel.isError();
        dialogRequestActive = true;
        if (reuse) {
            viewModel.notifyStateChanged();
        } else {
            startRequest(selectedRecipe);
        }
    }

    private boolean hasSameRecipe(final Recipe selected) {
        final Recipe current = requestedRecipe;
        return current == selected || current != null && selected != null
                && current.getId().equals(selected.getId())
                && current.getName().equals(selected.getName())
                && Objects.equals(current.getServings(), selected.getServings())
                && current.getInstructions().equals(selected.getInstructions())
                && sameIngredients(current.getIngredients(),
                selected.getIngredients());
    }

    private static boolean sameIngredients(
            final List<Ingredient> first, final List<Ingredient> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int index = 0; index < first.size(); index++) {
            final Ingredient left = first.get(index);
            final Ingredient right = second.get(index);
            if (!left.getName().equals(right.getName())
                    || !Objects.equals(left.getQuantity(), right.getQuantity())
                    || !Objects.equals(left.getUnit(), right.getUnit())) {
                return false;
            }
        }
        return true;
    }

    private void startRequest(Recipe selectedRecipe) {
        final long requestId = ++requestSequence;
        final ViewNutritionInputData inputData =
                new ViewNutritionInputData(requestId, selectedRecipe);
        final String recipeName = selectedRecipe == null
                ? "No recipe selected" : selectedRecipe.getName();
        final Integer servings = selectedRecipe == null
                ? null : selectedRecipe.getServings();
        requestedRecipe = selectedRecipe;
        viewModel.setLoading(requestId, recipeName, servings);
        cancelTask();

        currentTask = taskRunner.submit(
                () -> viewNutritionInteractor.execute(inputData),
                () -> viewModel.setError(requestId,
                        "Nutrition information could not be retrieved."));
    }

    /** Stops waiting and retains a settled result for the same selection. */
    public synchronized void closeDialog() {
        if (!viewModel.canKeepCompletedResult()) {
            requestedRecipe = null;
        }
        invalidateRequest();
    }

    /** Stops waiting and discards the current recipe snapshot. */
    public synchronized void cancelCurrentRequest() {
        requestedRecipe = null;
        invalidateRequest();
    }

    private void invalidateRequest() {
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
         *
         * @param task background work
         * @param onFailure callback for a failed task that was not cancelled
         * @return handle for requesting cancellation
         */
        Future<?> submit(Runnable task, Runnable onFailure);
    }
}
