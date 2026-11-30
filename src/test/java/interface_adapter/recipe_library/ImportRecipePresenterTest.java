package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import use_case.recipe_library.ImportRecipeOutputData;

class ImportRecipePresenterTest {

    @Test
    void successfulImportReportsTheNameAndAsksForARefresh() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            AtomicInteger refreshes = new AtomicInteger();
            ImportRecipePresenter presenter = new ImportRecipePresenter(
                    viewModel, refreshes::incrementAndGet);

            ImportRecipeOutputData output = new ImportRecipeOutputData("themealdb-52771", "Penne");
            assertEquals("themealdb-52771", output.getRecipeId());
            assertEquals("Penne", output.getRecipeName());

            presenter.prepareSuccessView(output);
            assertEquals("Imported Penne.", viewModel.getStatus());
            assertEquals(1, refreshes.get());

            presenter.prepareFailView("That recipe is already in your collection.");
            assertEquals("That recipe is already in your collection.", viewModel.getStatus());
            assertEquals(1, refreshes.get());
        });
    }

    @Test
    void updatesArePublishedWhenTheCallerIsOffTheEventThread() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicInteger refreshes = new AtomicInteger();
        ImportRecipePresenter presenter = new ImportRecipePresenter(
                viewModel, refreshes::incrementAndGet);

        presenter.prepareSuccessView(new ImportRecipeOutputData("themealdb-52771", "Penne"));
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Imported Penne.", viewModel.getStatus());
        assertEquals(1, refreshes.get());

        presenter.prepareFailView("Choose a recipe before importing it.");
        SwingUtilities.invokeAndWait(() -> { });
        assertEquals("Choose a recipe before importing it.", viewModel.getStatus());
    }
}
