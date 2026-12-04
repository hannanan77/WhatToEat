package view.nutrition;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;
import interface_adapter.view_nutrition.ViewNutritionController;
import interface_adapter.view_nutrition.ViewNutritionPresenter;
import interface_adapter.view_nutrition.ViewNutritionViewModel;
import use_case.view_nutrition.ViewNutritionOutputData;
import use_case.view_nutrition.ViewNutritionOutputData.NutritionValues;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingNutritionTaskRunnerTest {
    private static final long TIMEOUT_SECONDS = 5;
    private final SwingNutritionTaskRunner runner = new SwingNutritionTaskRunner();

    @Test
    void runsWorkOutsideTheEdtAndLeavesSuccessToTheTask() throws Exception {
        final AtomicBoolean workRanOnEdt = new AtomicBoolean(true);
        final AtomicInteger failures = new AtomicInteger();
        final CountDownLatch done = new CountDownLatch(1);

        final Future<?> task = observeCompletion(
                () -> workRanOnEdt.set(SwingUtilities.isEventDispatchThread()),
                failures::incrementAndGet, done);

        task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        await(done);
        assertFalse(workRanOnEdt.get());
        assertEquals(0, failures.get());
    }

    @Test
    void deliversAnUncaughtFailureExactlyOnceOnTheEdt() throws Exception {
        final IllegalStateException cause = new IllegalStateException("Background failure");
        final AtomicInteger failures = new AtomicInteger();
        final AtomicBoolean callbackRanOnEdt = new AtomicBoolean();
        final CountDownLatch done = new CountDownLatch(1);

        final Future<?> task = observeCompletion(() -> { throw cause; }, () -> {
            callbackRanOnEdt.set(SwingUtilities.isEventDispatchThread());
            failures.incrementAndGet();
        }, done);

        final ExecutionException thrown = assertThrows(ExecutionException.class,
                () -> task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertSame(cause, thrown.getCause());
        await(done);
        assertTrue(callbackRanOnEdt.get());
        assertEquals(1, failures.get());
    }

    @Test
    void cancellationInterruptsRunningWorkAndSuppressesItsFailure() throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch interrupted = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicInteger failures = new AtomicInteger();

        final Future<?> task = observeCompletion(() -> {
            started.countDown();
            try {
                release.await();
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                interrupted.countDown();
                throw new IllegalStateException("Cancelled during work", exception);
            }
        }, failures::incrementAndGet, done);

        try {
            await(started);
            assertTrue(task.cancel(true));
            await(interrupted);
            await(done);
            assertThrows(CancellationException.class, task::get);
            assertEquals(0, failures.get());
        }
        finally {
            release.countDown();
        }
    }

    @Test
    void openingWithAnActivePrefetchReusesTheRunningSwingTask() throws Exception {
        final Recipe recipe = new Recipe("rice", "Rice",
                List.of(new Ingredient("Rice", 100.0, "g")),
                List.of("Cook the rice."), null, 1);
        final ViewNutritionViewModel model = new ViewNutritionViewModel();
        final ViewNutritionPresenter presenter = new ViewNutritionPresenter(model);
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch published = new CountDownLatch(1);
        final AtomicInteger calls = new AtomicInteger();
        final ViewNutritionController controller = new ViewNutritionController(input -> {
            calls.incrementAndGet();
            started.countDown();
            await(release);
            final NutritionValues values = new NutritionValues(100.0, 2.0, 20.0, 1.0);
            presenter.prepareSuccessView(new ViewNutritionOutputData(input.getRequestId(),
                    recipe.getId(), recipe.getName(), 1, values, values, List.of(),
                    List.of(), true, true, false));
            published.countDown();
        }, model, runner);

        try {
            SwingUtilities.invokeAndWait(() -> controller.prefetch(recipe));
            await(started);
            SwingUtilities.invokeAndWait(() -> controller.execute(recipe));
            assertTrue(model.isLoading());
            release.countDown();
            await(published);
            assertEquals(1, calls.get());
            assertTrue(model.isDataAvailable());
        }
        finally {
            release.countDown();
            SwingUtilities.invokeAndWait(controller::cancelCurrentRequest);
        }
    }

    private Future<?> observeCompletion(final Runnable work, final Runnable onFailure,
                                        final CountDownLatch done) throws Exception {
        final AtomicReference<Future<?>> task = new AtomicReference<>();
        final CountDownLatch observed = new CountDownLatch(1);
        try {
            SwingUtilities.invokeAndWait(() -> {
                final Future<?> handle = runner.submit(() -> {
                    await(observed);
                    work.run();
                }, onFailure);
                // Observe SwingWorker's done event without a delay or polling.
                ((SwingWorker<?, ?>) handle).addPropertyChangeListener(event -> {
                    if ("state".equals(event.getPropertyName())
                            && SwingWorker.StateValue.DONE.equals(event.getNewValue())) {
                        done.countDown();
                    }
                });
                task.set(handle);
            });
        }
        finally {
            observed.countDown();
        }
        return task.get();
    }

    private static void await(final CountDownLatch latch) {
        try {
            assertTrue(latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS), "Timed out waiting for task");
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
