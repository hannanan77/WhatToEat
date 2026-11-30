package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class BrowseSavedRecipesControllerTest {

    @Test
    void executeShowsLoadingAndReadsTheLibraryOffTheEventThread() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicBoolean onEventThread = new AtomicBoolean(true);
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        BrowseSavedRecipesController controller = new BrowseSavedRecipesController(() -> {
            onEventThread.set(SwingUtilities.isEventDispatchThread());
            finished.countDown();
        }, viewModel);

        controller.execute();

        assertEquals("Loading your collection...", viewModel.getStatus());
        assertTrue(finished.await(3, TimeUnit.SECONDS));
        assertFalse(onEventThread.get());
    }

    @Test
    void executeRunsTheLoadedCallbackOnTheEventThread() throws Exception {
        CountDownLatch loaded = new CountDownLatch(1);
        AtomicBoolean onEventThread = new AtomicBoolean();
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        BrowseSavedRecipesController controller = new BrowseSavedRecipesController(
                () -> { }, viewModel);

        controller.execute(() -> {
            onEventThread.set(SwingUtilities.isEventDispatchThread());
            loaded.countDown();
        });

        assertTrue(loaded.await(3, TimeUnit.SECONDS));
        assertTrue(onEventThread.get());
    }
}
