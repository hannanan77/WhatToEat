package use_case.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;

class RecipeLibraryInteractorCoverageTest {

    @Test
    void browseReportsUnreadableStorage() {
        RecordingBrowse browse = new RecordingBrowse();
        new BrowseSavedRecipesInteractor(new FailingLibrary(), browse).execute();
        assertEquals("Saved recipes could not be read.", browse.failure);
    }

    @Test
    void searchRejectsNullInputAndUnreadableApiData() {
        RecordingSearch search = new RecordingSearch();
        new SearchOnlineRecipesInteractor(new EmptyGateway(), new MemoryLibrary(), search)
                .execute(null);
        assertEquals("Enter a recipe name.", search.failure);

        EmptyGateway gateway = new EmptyGateway();
        gateway.failMessage = "body could not be read";
        new SearchOnlineRecipesInteractor(gateway, new MemoryLibrary(), search)
                .execute(new SearchOnlineRecipesInputData("pasta"));
        assertEquals("TheMealDB returned data that could not be read.", search.failure);
    }

    @Test
    void importCoversValidationCacheFailureAndDuplicateSave() {
        RecordingImport importer = new RecordingImport();
        MemoryLibrary library = new MemoryLibrary();
        EmptyGateway gateway = new EmptyGateway();
        FailingCache cache = new FailingCache();

        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(null);
        assertEquals("Choose a recipe before importing it.", importer.failure);

        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("   "));
        assertEquals("Choose a recipe before importing it.", importer.failure);

        library.existingSource = "52771";
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("This recipe is already in your collection.", importer.failure);

        library.existingSource = null;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("That recipe is no longer available.", importer.failure);

        gateway.recipe = penne();
        cache.fail = true;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("themealdb-52771", importer.success.getRecipeId());
        assertEquals("https://example.test/penne.jpg", library.saved.getImageUrl());

        library.duplicateOnSave = true;
        importer.success = null;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("This recipe is already in your collection.", importer.failure);

        library.duplicateOnSave = false;
        library.failSave = true;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("TheMealDB could not be reached. Check your connection and try again.",
                importer.failure);

        library.failSave = false;
        gateway.failFind = true;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("TheMealDB could not be reached. Check your connection and try again.",
                importer.failure);
        gateway.failFind = false;

        cache.fail = false;
        cache.blank = true;
        library.failSave = false;
        new ImportRecipeInteractor(gateway, library, cache, importer)
                .execute(new ImportRecipeInputData("52771"));
        assertEquals("https://example.test/penne.jpg", library.saved.getImageUrl());
    }

    @Test
    void deleteRejectsANullRequest() {
        RecordingDelete delete = new RecordingDelete();
        new DeleteRecipeInteractor(new MemoryLibrary(), delete).execute(null);
        assertEquals(DeleteRecipeInteractor.FAILURE, delete.failure);
        assertNull(delete.success);
    }

    @Test
    void onlineRecipeHelpersIdentifyImportedIds() {
        assertEquals("themealdb-52771", OnlineRecipe.idForMeal("52771"));
        assertTrue(OnlineRecipe.isImportedRecipeId("themealdb-52771"));
        assertTrue(!OnlineRecipe.isImportedRecipeId("oats"));
        assertTrue(!OnlineRecipe.isImportedRecipeId(null));
        DuplicateRecipeException exception = new DuplicateRecipeException("dup");
        assertEquals("dup", exception.getMessage());
    }

    private static OnlineRecipe penne() {
        return new OnlineRecipe("52771", "Penne", "Pasta",
                "https://example.test/penne.jpg",
                List.of(new Ingredient("pasta", 200.0, "g")),
                List.of("Boil."));
    }

    private static final class RecordingBrowse implements BrowseSavedRecipesOutputBoundary {
        private String failure;

        @Override
        public void prepareSuccessView(BrowseSavedRecipesOutputData outputData) {
        }

        @Override
        public void prepareFailView(String errorMessage) {
            failure = errorMessage;
        }
    }

    private static final class RecordingSearch implements SearchOnlineRecipesOutputBoundary {
        private String failure;

        @Override
        public void prepareSuccessView(SearchOnlineRecipesOutputData outputData) {
        }

        @Override
        public void prepareFailView(String errorMessage) {
            failure = errorMessage;
        }
    }

    private static final class RecordingImport implements ImportRecipeOutputBoundary {
        private ImportRecipeOutputData success;
        private String failure;

        @Override
        public void prepareSuccessView(ImportRecipeOutputData outputData) {
            success = outputData;
        }

        @Override
        public void prepareFailView(String errorMessage) {
            failure = errorMessage;
        }
    }

    private static final class RecordingDelete implements DeleteRecipeOutputBoundary {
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

    private static final class EmptyGateway implements OnlineRecipeGateway {
        private OnlineRecipe recipe;
        private String failMessage;
        private boolean failFind;

        @Override
        public List<OnlineRecipe> searchByName(String name) throws IOException {
            if (failMessage != null) {
                throw new IOException(failMessage);
            }
            return List.of();
        }

        @Override
        public Optional<OnlineRecipe> findByMealId(String mealId) throws IOException {
            if (failFind) {
                throw new IOException("offline");
            }
            return Optional.ofNullable(recipe);
        }
    }

    private static final class FailingCache implements RecipeImageCache {
        private boolean fail;
        private boolean blank;

        @Override
        public String cache(String recipeId, String remoteUrl) throws IOException {
            if (fail) {
                throw new IOException("image");
            }
            return blank ? "  " : remoteUrl;
        }
    }

    private static final class FailingLibrary implements RecipeLibraryDataAccessInterface {
        @Override
        public List<RecipeLibraryRecord> findAll() throws IOException {
            throw new IOException("unreadable");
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

    private static final class MemoryLibrary implements RecipeLibraryDataAccessInterface {
        private String existingSource;
        private boolean duplicateOnSave;
        private boolean failSave;
        private Recipe saved;

        @Override
        public List<RecipeLibraryRecord> findAll() {
            return new ArrayList<>();
        }

        @Override
        public Optional<RecipeLibraryRecord> findById(String id) {
            return Optional.empty();
        }

        @Override
        public boolean existsBySourceId(String sourceId) {
            return existingSource != null && existingSource.equals(sourceId);
        }

        @Override
        public void saveImported(Recipe recipe, String sourceId, String category, String attribution)
                throws IOException, DuplicateRecipeException {
            if (duplicateOnSave) {
                throw new DuplicateRecipeException("dup");
            }
            if (failSave) {
                throw new IOException("disk");
            }
            saved = recipe;
        }

        @Override
        public void delete(String recipeId) {
        }
    }
}
