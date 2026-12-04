package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class DeleteRecipeControllerTest {

    @Test
    void successfulDeleteDoesNotRestoreTheCollection() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        DeleteRecipeController controller = new DeleteRecipeController(
                input -> assertEquals("oats", input.getRecipeId()),
                viewModel,
                onLoaded -> done.countDown());

        controller.execute("oats");
        waitUntilIdle();
        assertEquals(1, done.getCount());
    }

    @Test
    void executionFailureRestoresThenRefreshes() throws Exception {
        CountDownLatch refreshed = new CountDownLatch(1);
        List<String> statuses = new ArrayList<>();
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        viewModel.addPropertyChangeListener(event -> {
            if ("status".equals(event.getPropertyName())) {
                statuses.add(viewModel.getStatus());
            }
        });
        DeleteRecipeController controller = new DeleteRecipeController(
                input -> {
                    throw new IllegalStateException("disk");
                },
                viewModel,
                onLoaded -> {
                    onLoaded.run();
                    refreshed.countDown();
                });

        controller.execute("oats");
        assertTrue(refreshed.await(5, TimeUnit.SECONDS));
        waitUntilIdle();
        assertTrue(statuses.contains("Could not delete the recipe."));
    }

    private static void waitUntilIdle() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
        });
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {
        });
    }
}
