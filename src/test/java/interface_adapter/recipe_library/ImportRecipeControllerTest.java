package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class ImportRecipeControllerTest {

    @Test
    void executePassesTheMealIdAfterShowingImporting() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<String> mealId = new AtomicReference<>();
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        ImportRecipeController controller = new ImportRecipeController(input -> {
            mealId.set(input.getMealId());
            finished.countDown();
        }, viewModel);

        controller.execute("52771");

        assertEquals("Importing recipe...", viewModel.getStatus());
        assertTrue(finished.await(3, TimeUnit.SECONDS));
        assertEquals("52771", mealId.get());
    }
}
