package view.nutrition;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;

import javax.swing.SwingWorker;

import interface_adapter.view_nutrition.ViewNutritionController.BackgroundTaskRunner;

/** Runs Nutrition work off the EDT and reports failures on it. */
public final class SwingNutritionTaskRunner implements BackgroundTaskRunner {

    @Override
    public Future<?> submit(final Runnable task, final Runnable onFailure) {
        final SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                task.run();
                return null;
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException exception) {
                    onFailure.run();
                }
            }
        };
        worker.execute();
        return worker;
    }
}
