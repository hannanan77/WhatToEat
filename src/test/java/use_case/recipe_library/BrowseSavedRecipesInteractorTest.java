package use_case.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import entity.Recipe;

class BrowseSavedRecipesInteractorTest {

    @Test
    void executePresentsTheLibraryOrAReadFailure() {
        Recipe recipe = new Recipe("oats", "Morning oats",
                List.of(new entity.Ingredient("oats", 80.0, "g")),
                List.of("Simmer until soft"),
                null,
                2);
        RecipeLibraryRecord record = new RecipeLibraryRecord(
                recipe, "Breakfast", null, null, null);
        RecordingPresenter presenter = new RecordingPresenter();

        new BrowseSavedRecipesInteractor(new Library(List.of(record), false), presenter).execute();
        assertSame(record, presenter.success.getRecipes().get(0));

        new BrowseSavedRecipesInteractor(new Library(List.of(), true), presenter).execute();
        assertEquals("Saved recipes could not be read.", presenter.failure);
    }

    private static final class RecordingPresenter implements BrowseSavedRecipesOutputBoundary {
        private BrowseSavedRecipesOutputData success;
        private String failure;

        @Override
        public void prepareSuccessView(BrowseSavedRecipesOutputData outputData) {
            success = outputData;
        }

        @Override
        public void prepareFailView(String errorMessage) {
            failure = errorMessage;
        }
    }

    private static final class Library implements RecipeLibraryDataAccessInterface {
        private final List<RecipeLibraryRecord> recipes;
        private final boolean fail;

        private Library(List<RecipeLibraryRecord> recipes, boolean fail) {
            this.recipes = recipes;
            this.fail = fail;
        }

        @Override
        public List<RecipeLibraryRecord> findAll() throws IOException {
            if (fail) {
                throw new IOException("unreadable");
            }
            return recipes;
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
    }
}
