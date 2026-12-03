package interface_adapter.view_nutrition;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;
import use_case.view_nutrition.ViewNutritionInputData;
import use_case.view_nutrition.ViewNutritionOutputData;
import use_case.view_nutrition.ViewNutritionOutputData.NutritionValues;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViewNutritionControllerTest {
    private final ViewNutritionViewModel viewModel = new ViewNutritionViewModel();
    private final ViewNutritionPresenter presenter = new ViewNutritionPresenter(viewModel);
    private final List<ViewNutritionInputData> inputs = new ArrayList<>();
    private final ControlledRunner runner = new ControlledRunner();
    private final ViewNutritionController controller =
            new ViewNutritionController(inputs::add, viewModel, runner);

    @Test
    void submitsAnOrdinaryRequestAndShowsItsResult() {
        final Recipe recipe = recipe("Recipe A");
        controller.execute(recipe);

        assertTrue(viewModel.isLoading());
        assertEquals("Recipe A", viewModel.getRecipeName());
        assertTrue(inputs.isEmpty());

        runner.task(0).run();
        assertSame(recipe, inputs.get(0).getRecipe());
        publish(inputs.get(0));
        assertFalse(viewModel.isLoading());
        assertTrue(viewModel.isDataAvailable());
    }

    @Test
    void opensDuringAPendingPrefetchWithoutSubmittingAnotherTask() {
        final Recipe recipe = recipe("Recipe A");
        controller.prefetch(recipe);
        controller.execute(recipe);

        assertEquals(1, runner.tasks.size());
        assertTrue(viewModel.isLoading());
        assertFalse(runner.task(0).isCancelled());

        runner.task(0).run();
        publish(inputs.get(0));
        assertTrue(viewModel.isDataAvailable());
    }

    @Test
    void completedPrefetchRefreshesTheDialogWithoutAnotherLookup() {
        final Recipe recipe = recipe("Recipe A");
        controller.prefetch(recipe);
        controller.prefetch(recipe);
        runner.task(0).run();
        publish(inputs.get(0));
        final List<Boolean> displayedLoadingStates = new ArrayList<>();
        viewModel.addPropertyChangeListener(event -> displayedLoadingStates.add(viewModel.isLoading()));

        controller.execute(recipe);
        controller.prefetch(recipe("Recipe B"));

        assertEquals(List.of(false), displayedLoadingStates);
        assertEquals(1, runner.tasks.size());
        assertEquals("Recipe A", viewModel.getRecipeName());
        assertTrue(viewModel.isDataAvailable());
    }

    @Test
    void openingAfterPrefetchFailureStartsAFreshRequest() {
        final Recipe recipe = recipe("Recipe A");
        controller.prefetch(recipe);
        runner.task(0).run();
        runner.task(0).onFailure.run();
        assertTrue(viewModel.isError());
        assertEquals("Nutrition information could not be retrieved.", viewModel.getStatusMessage());

        controller.execute(recipe);
        assertTrue(viewModel.isLoading());
        assertFalse(viewModel.isError());
        assertEquals(2, runner.tasks.size());

        runner.task(1).run();
        assertTrue(inputs.get(1).getRequestId() > inputs.get(0).getRequestId());
        publish(inputs.get(1));
        assertTrue(viewModel.isDataAvailable());
    }

    @Test
    void clearingSelectionCancelsPrefetchAndRejectsLateWorkerFailure() {
        controller.prefetch(null);
        assertTrue(runner.tasks.isEmpty());
        controller.prefetch(recipe("Recipe A"));
        controller.prefetch(null);
        assertTrue(runner.task(0).isCancelled());

        controller.execute(recipe("Recipe B"));
        runner.task(1).run();
        publish(inputs.get(0));
        runner.task(0).onFailure.run();

        assertEquals("Recipe B", viewModel.getRecipeName());
        assertTrue(viewModel.isDataAvailable());
        assertFalse(viewModel.isError());
    }

    @Test
    void replacingSelectionCancelsOnlyThePreviousPrefetch() {
        final Recipe replacement = recipe("Recipe B");
        controller.prefetch(recipe("Recipe A"));
        controller.prefetch(replacement);
        controller.execute(replacement);

        assertEquals(2, runner.tasks.size());
        assertTrue(runner.task(0).isCancelled());
        assertFalse(runner.task(1).isCancelled());
        runner.task(0).run();
        runner.task(1).run();
        assertEquals(1, inputs.size());
        assertSame(replacement, inputs.get(0).getRecipe());
    }

    @Test
    void lateSuccessCannotOverwriteTheNewerRecipe() {
        controller.execute(recipe("Recipe A"));
        runner.task(0).run();
        controller.execute(recipe("Recipe B"));
        runner.task(1).run();

        publish(inputs.get(1));
        publish(inputs.get(0));

        assertEquals("Recipe B", viewModel.getRecipeName());
    }

    @Test
    void forwardsAMissingRecipeAndAllowsRepeatedCancellation() {
        controller.execute(null);
        assertEquals("No recipe selected", viewModel.getRecipeName());
        assertEquals("Servings unavailable", viewModel.getServings());
        runner.task(0).run();
        assertNull(inputs.get(0).getRecipe());
        controller.cancelCurrentRequest();
        controller.cancelCurrentRequest();
    }

    private void publish(final ViewNutritionInputData input) {
        final Recipe selected = input.getRecipe();
        final NutritionValues values = new NutritionValues(200.0, 15.0, 8.0, 10.0);
        presenter.prepareSuccessView(new ViewNutritionOutputData(input.getRequestId(),
                selected.getId(), selected.getName(), 1, values, values, List.of(),
                List.of(), true, true, false));
    }

    private static Recipe recipe(final String name) {
        return new Recipe(name, name, List.of(new Ingredient("Rice", 100.0, "g")),
                List.of("Cook the rice."), null, 1);
    }

    private static final class ControlledRunner implements ViewNutritionController.BackgroundTaskRunner {
        private final List<ControlledTask> tasks = new ArrayList<>();

        @Override
        public Future<?> submit(final Runnable work, final Runnable onFailure) {
            final ControlledTask task = new ControlledTask(work, onFailure);
            tasks.add(task);
            return task;
        }

        private ControlledTask task(final int index) {
            return tasks.get(index);
        }
    }

    private static final class ControlledTask extends FutureTask<Void> {
        private final Runnable onFailure;

        ControlledTask(final Runnable work, final Runnable onFailure) {
            super(work, null);
            this.onFailure = onFailure;
        }
    }
}
