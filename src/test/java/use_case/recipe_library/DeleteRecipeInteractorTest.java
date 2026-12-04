package use_case.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;

class DeleteRecipeInteractorTest {

    @Test
    void deletesASavedRecipe() {
        MemoryLibrary library = new MemoryLibrary();
        library.add(recipe("oats"));
        RecordingPresenter presenter = new RecordingPresenter();

        new DeleteRecipeInteractor(library, presenter)
                .execute(new DeleteRecipeInputData("oats"));

        assertTrue(library.records.isEmpty());
        assertEquals("oats", presenter.success.getRecipeId());
    }

    @Test
    void missingIdsAreIgnoredAndReportedAsSuccess() {
        MemoryLibrary library = new MemoryLibrary();
        RecordingPresenter presenter = new RecordingPresenter();

        new DeleteRecipeInteractor(library, presenter)
                .execute(new DeleteRecipeInputData("missing"));

        assertEquals("missing", presenter.success.getRecipeId());
    }

    @Test
    void blankIdsFailWithoutTouchingStorage() {
        MemoryLibrary library = new MemoryLibrary();
        RecordingPresenter presenter = new RecordingPresenter();

        new DeleteRecipeInteractor(library, presenter)
                .execute(new DeleteRecipeInputData("  "));

        assertEquals(0, library.deletes);
        assertEquals(DeleteRecipeInteractor.FAILURE, presenter.failure);
    }

    @Test
    void storageErrorsAreReported() {
        MemoryLibrary library = new MemoryLibrary();
        library.fail = true;
        RecordingPresenter presenter = new RecordingPresenter();

        new DeleteRecipeInteractor(library, presenter)
                .execute(new DeleteRecipeInputData("oats"));

        assertEquals(DeleteRecipeInteractor.FAILURE, presenter.failure);
    }

    private static Recipe recipe(String id) {
        return new Recipe(
                id,
                "Morning oats",
                List.of(new Ingredient("oats", 1.0, "cup")),
                List.of("Cook."),
                null,
                1);
    }

    private static final class RecordingPresenter implements DeleteRecipeOutputBoundary {
        private DeleteRecipeOutputData success;
        private String failure;

        @Override
        public void prepareSuccessView(DeleteRecipeOutputData outputData) {
            success = outputData;
        }

        @Override
        public void prepareFailView(String errorMessage) {
            failure = errorMessage;
        }
    }

    private static final class MemoryLibrary implements RecipeLibraryDataAccessInterface {
        private final Map<String, RecipeLibraryRecord> records = new LinkedHashMap<>();
        private boolean fail;
        private int deletes;

        void add(Recipe recipe) {
            records.put(recipe.getId(), new RecipeLibraryRecord(
                    recipe, null, null, null, null));
        }

        @Override
        public List<RecipeLibraryRecord> findAll() {
            return new ArrayList<>(records.values());
        }

        @Override
        public Optional<RecipeLibraryRecord> findById(String id) {
            return Optional.ofNullable(records.get(id));
        }

        @Override
        public boolean existsBySourceId(String sourceId) {
            return false;
        }

        @Override
        public void saveImported(Recipe recipe, String sourceId, String category, String attribution) {
        }

        @Override
        public void delete(String recipeId) throws IOException {
            deletes++;
            if (fail) {
                throw new IOException("unreadable");
            }
            records.remove(recipeId);
        }
    }
}
