package interface_adapter.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.BrowseSavedRecipesOutputData;
import use_case.recipe_library.ImportRecipeOutputData;
import use_case.recipe_library.OnlineRecipe;
import use_case.recipe_library.OnlineRecipeMatch;
import use_case.recipe_library.RecipeLibraryRecord;
import use_case.recipe_library.SearchOnlineRecipesOutputData;

class RecipeLibraryAdapterCoverageTest {

    @Test
    void browsePresenterPublishesEmptyAndPopulatedCollections() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        BrowseSavedRecipesPresenter presenter = new BrowseSavedRecipesPresenter(viewModel);

        SwingUtilities.invokeAndWait(() -> presenter.prepareSuccessView(
                new BrowseSavedRecipesOutputData(List.of())));
        assertEquals("Your collection is empty. Search TheMealDB to import a recipe.",
                viewModel.getStatus());

        Recipe recipe = recipe();
        SwingUtilities.invokeAndWait(() -> presenter.prepareSuccessView(
                new BrowseSavedRecipesOutputData(List.of(
                        new RecipeLibraryRecord(recipe, "Breakfast", null, null, "saved")))));
        assertTrue(viewModel.getStatus().contains("1 saved recipe"));
        assertEquals("saved", viewModel.getRecipes().get(0).getAttribution());

        CountDownLatch failed = new CountDownLatch(1);
        viewModel.addPropertyChangeListener(event -> {
            if ("status".equals(event.getPropertyName())
                    && "Saved recipes could not be read.".equals(viewModel.getStatus())) {
                failed.countDown();
            }
        });
        new Thread(() -> presenter.prepareFailView("Saved recipes could not be read.")).start();
        assertTrue(failed.await(5, TimeUnit.SECONDS));
    }

    @Test
    void searchPresenterFormatsOneOrManyMatchesAndStaleResponses() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        SearchOnlineRecipesPresenter presenter = new SearchOnlineRecipesPresenter(viewModel);
        OnlineRecipe online = new OnlineRecipe("52771", "Penne", "Pasta",
                "https://example.test/p.jpg",
                List.of(new Ingredient("pasta", 200.0, "g")),
                List.of("Boil."));
        SwingUtilities.invokeAndWait(() -> presenter.prepareSuccessView(
                new SearchOnlineRecipesOutputData("penne", List.of(
                        new OnlineRecipeMatch(online, true)))));
        assertTrue(viewModel.getStatus().contains("1 online recipe found"));
        assertFalse(viewModel.getRecipes().get(0).isImportable());

        SwingUtilities.invokeAndWait(() -> presenter.prepareSuccessView(
                new SearchOnlineRecipesOutputData("soup", List.of(
                        new OnlineRecipeMatch(online, false),
                        new OnlineRecipeMatch(new OnlineRecipe("2", "Soup", "Starter", null,
                                List.of(new Ingredient("broth", 1.0, "cup")),
                                List.of("Simmer.")), false)))));
        assertTrue(viewModel.getStatus().contains("2 online recipes found"));

        SwingUtilities.invokeAndWait(() -> presenter.prepareFailView("offline"));
        assertEquals("offline", viewModel.getStatus());

        int first = presenter.startRequest();
        presenter.startRequest();
        SwingUtilities.invokeAndWait(() -> presenter.runRequest(first, () -> presenter.prepareSuccessView(
                new SearchOnlineRecipesOutputData("stale", List.of()))));
        assertEquals("offline", viewModel.getStatus());
    }

    @Test
    void importPresenterRefreshesOnSuccessFromABackgroundThread() throws Exception {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        CountDownLatch refreshed = new CountDownLatch(1);
        ImportRecipePresenter presenter = new ImportRecipePresenter(viewModel, refreshed::countDown);
        new Thread(() -> presenter.prepareSuccessView(
                new ImportRecipeOutputData("themealdb-1", "Penne"))).start();
        assertTrue(refreshed.await(5, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() ->
                assertEquals("Imported Penne.", viewModel.getStatus()));

        SwingUtilities.invokeAndWait(() -> presenter.prepareFailView("Choose a recipe before importing it."));
        assertEquals("Choose a recipe before importing it.", viewModel.getStatus());
    }

    @Test
    void browseImportAndDeleteControllersRunOnWorkers() throws Exception {
        CountDownLatch browsed = new CountDownLatch(1);
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        new BrowseSavedRecipesController(() -> {
        }, viewModel).execute();
        new BrowseSavedRecipesController(() -> {
        }, viewModel).execute(browsed::countDown);
        assertTrue(browsed.await(5, TimeUnit.SECONDS));

        AtomicReference<String> imported = new AtomicReference<>();
        new ImportRecipeController(input -> imported.set(input.getMealId()), viewModel)
                .execute("52771");
        waitUntilIdle();
        assertEquals("52771", imported.get());

        AtomicBoolean deleted = new AtomicBoolean();
        new DeleteRecipeController(input -> {
            assertEquals("oats", input.getRecipeId());
            deleted.set(true);
        }, viewModel, onLoaded -> {
        }).execute("oats");
        waitUntilIdle();
        assertTrue(deleted.get());
    }

    @Test
    void viewModelCopiesRecipesAndFiresStatus() {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
        AtomicBoolean status = new AtomicBoolean();
        viewModel.addPropertyChangeListener(event -> {
            if ("status".equals(event.getPropertyName())) {
                status.set(true);
            }
        });
        viewModel.setStatus("Loading your collection...");
        assertTrue(status.get());
        assertTrue(viewModel.getRecipes().isEmpty());
        assertEquals("Loading your collection...", viewModel.getStatus());
    }

    private static Recipe recipe() {
        return new Recipe("oats", "Oats",
                List.of(new Ingredient("oats", 1.0, "cup")),
                List.of("Soak."), null, 1);
    }

    private static void waitUntilIdle() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
        });
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {
        });
    }
}
