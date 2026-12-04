package app;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import data_access.recipe_library.TheMealDbRecipeMapper;
import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.OnlineRecipe;
import use_case.recipe_library.OnlineRecipeGateway;
import use_case.recipe_library.RecipeImageCache;
import use_case.recipe_library.RecipeLibraryDataAccessInterface;
import use_case.recipe_library.RecipeLibraryRecord;
import view.recipe_library.RecipesPanel;

class RecipeLibraryAssemblyTest {

    @Test
    void wiresTheLibraryViewAndReloadsTheCollection() throws Exception {
        CountDownLatch loaded = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            RecipeLibraryAssembly assembly = new RecipeLibraryAssembly(
                    new InMemoryLibrary(), new NoImageCache(), new EmptyGateway());
            RecipesPanel view = assembly.getView();
            assertNotNull(view);
            assembly.loadCollection();
            assembly.loadCollection(loaded::countDown);
            javax.swing.AbstractButton search = button(view, "recipes-search-online");
            assertNotNull(search);
            search.doClick();
            view.setImportAction(null);
            view.setRecipeSelectionAction(null);
            view.setRecipeSelectionFailedAction(null);
            view.setOnlineSearchAction(null);
        });
        assertTrue(loaded.await(5, TimeUnit.SECONDS));
    }

    @Test
    void mapperHasAHiddenConstructorForTheUtilityClass() throws Exception {
        Constructor<TheMealDbRecipeMapper> constructor =
                TheMealDbRecipeMapper.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }

    @Test
    void recipeSearchPreviewOpensTheLibraryWindow() throws Exception {
        Method show = RecipeSearchPreview.class.getDeclaredMethod("show");
        show.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            try {
                show.invoke(null);
            }
            catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        new RecipeSearchPreview();
        new RecipesPanelPreview();
        RecipeSearchPreview.main(new String[0]);
        Thread.sleep(300);
        SwingUtilities.invokeAndWait(() -> {
            for (java.awt.Window window : java.awt.Window.getWindows()) {
                window.dispose();
            }
        });
        AtomicBoolean previewed = new AtomicBoolean();
        Method showRecipes = RecipesPanelPreview.class.getDeclaredMethod("showPreview");
        showRecipes.setAccessible(true);
        SwingUtilities.invokeAndWait(() -> {
            try {
                showRecipes.invoke(null);
                previewed.set(true);
            }
            catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        RecipesPanelPreview.main(new String[0]);
        Thread.sleep(200);
        assertTrue(previewed.get());
        SwingUtilities.invokeAndWait(() -> {
            for (java.awt.Window window : java.awt.Window.getWindows()) {
                window.dispose();
            }
        });
    }

    private static javax.swing.AbstractButton button(java.awt.Component root, String name) {
        if (name.equals(root.getName()) && root instanceof javax.swing.AbstractButton) {
            return (javax.swing.AbstractButton) root;
        }
        if (root instanceof java.awt.Container) {
            for (java.awt.Component child : ((java.awt.Container) root).getComponents()) {
                javax.swing.AbstractButton found = button(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class InMemoryLibrary implements RecipeLibraryDataAccessInterface {
        @Override
        public List<RecipeLibraryRecord> findAll() {
            return List.of(new RecipeLibraryRecord(
                    new Recipe("oats", "Oats",
                            List.of(new Ingredient("oats", 1.0, "cup")),
                            List.of("Soak."), null, 1),
                    "Breakfast", null, null, null));
        }

        @Override
        public Optional<RecipeLibraryRecord> findById(String id) {
            return Optional.empty();
        }

        @Override
        public boolean existsBySourceId(String sourceId) {
            return false;
        }

        @Override
        public void saveImported(Recipe recipe, String sourceId, String category, String attribution) {
        }

        @Override
        public void delete(String recipeId) {
        }
    }

    private static final class NoImageCache implements RecipeImageCache {
        @Override
        public String cache(String recipeId, String remoteUrl) {
            return remoteUrl;
        }
    }

    private static final class EmptyGateway implements OnlineRecipeGateway {
        @Override
        public List<OnlineRecipe> searchByName(String name) throws IOException {
            return List.of();
        }

        @Override
        public Optional<OnlineRecipe> findByMealId(String mealId) {
            return Optional.empty();
        }
    }
}
