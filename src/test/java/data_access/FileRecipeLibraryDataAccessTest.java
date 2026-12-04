package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.DuplicateRecipeException;
import use_case.recipe_library.RecipeLibraryRecord;

class FileRecipeLibraryDataAccessTest {

    @TempDir
    Path tempDir;

    @Test
    void defaultFileLivesUnderTheUserHome() {
        assertTrue(FileRecipeLibraryDataAccess.defaultFile().toString()
                .contains(".whattoeat"));
    }

    @Test
    void findsDeletesAndIgnoresMissingSourceIds() throws Exception {
        Path file = tempDir.resolve("recipes.json");
        FileRecipeLibraryDataAccess library = new FileRecipeLibraryDataAccess(file);
        Recipe oats = recipe("oats", "Oats", null, 1);
        library.save(oats);

        assertTrue(library.findById("oats").isPresent());
        assertTrue(library.findById("missing").isEmpty());
        assertFalse(library.existsBySourceId(null));
        assertFalse(library.existsBySourceId("  "));
        assertFalse(library.existsBySourceId("52771"));

        library.delete("missing");
        assertEquals(1, library.findAll().size());
        library.delete("oats");
        assertTrue(library.findAll().isEmpty());
    }

    @Test
    void importedRecipesRequireASourceIdAndPreserveNullOptionalFields() throws Exception {
        FileRecipeLibraryDataAccess library =
                new FileRecipeLibraryDataAccess(tempDir.resolve("recipes.json"));
        Recipe recipe = recipe("themealdb-1", "Soup", null, null);
        assertThrows(IOException.class,
                () -> library.saveImported(recipe, "  ", "Dinner", "attr"));
        assertThrows(IOException.class,
                () -> library.saveImported(recipe, null, "Dinner", "attr"));
        library.saveImported(recipe, "1", null, null);
        RecipeLibraryRecord record = library.findAll().get(0);
        assertNull(record.getCategory());
        assertNull(record.getAttribution());
        assertEquals("1", record.getSourceId());
        assertEquals("TheMealDB", record.getSourceName());
        assertNull(record.getRecipe().getServings());
        assertNull(record.getRecipe().getImageUrl());
    }

    @Test
    void blankJsonIsTreatedAsAnEmptyLibraryAndBrokenJsonIsRejected() throws Exception {
        Path blank = tempDir.resolve("blank.json");
        Files.writeString(blank, "   ");
        assertTrue(new FileRecipeLibraryDataAccess(blank).findAll().isEmpty());

        Path missingKey = tempDir.resolve("missing-key.json");
        Files.writeString(missingKey, "{\"other\":[]}");
        assertThrows(IOException.class, () -> new FileRecipeLibraryDataAccess(missingKey).findAll());

        Path nullRecipes = tempDir.resolve("null-recipes.json");
        Files.writeString(nullRecipes, "{\"recipes\":null}");
        assertThrows(IOException.class, () -> new FileRecipeLibraryDataAccess(nullRecipes).findAll());

        Path invalidRow = tempDir.resolve("invalid-row.json");
        Files.writeString(invalidRow, "{\"recipes\":[{\"id\":\"x\"}]}");
        assertThrows(IOException.class, () -> new FileRecipeLibraryDataAccess(invalidRow).findAll());
    }

    @Test
    void parseRecipeObjectsReadsAnArray() throws Exception {
        List<org.json.JSONObject> objects = FileRecipeLibraryDataAccess.parseRecipeObjects(
                "{\"recipes\":[{\"id\":\"a\"}]}");
        assertEquals("a", objects.get(0).getString("id"));
        assertTrue(FileRecipeLibraryDataAccess.parseRecipeObjects("").isEmpty());
    }

    @Test
    void emptyAttributionAndWhitespaceImageAreNormalizedOnRead() throws Exception {
        Path file = tempDir.resolve("normalized.json");
        Files.writeString(file, "{\n  \"recipes\": [{\n"
                + "    \"id\": \"oats\",\n"
                + "    \"name\": \"Oats\",\n"
                + "    \"ingredients\": [{\"name\":\"oats\",\"quantity\":1,\"unit\":\"cup\"}],\n"
                + "    \"instructions\": [\"Cook.\"],\n"
                + "    \"imageUrl\": \"  \",\n"
                + "    \"attribution\": \"\"\n"
                + "  }]\n}");
        RecipeLibraryRecord record = new FileRecipeLibraryDataAccess(file).findAll().get(0);
        assertNull(record.getRecipe().getImageUrl());
        assertNull(record.getAttribution());
    }

    @Test
    void writesWhenTheFileHasNoParentDirectory() throws Exception {
        Path file = Path.of("whattoeat-library-coverage.json");
        try {
            FileRecipeLibraryDataAccess library = new FileRecipeLibraryDataAccess(file);
            library.save(recipe("oats", "Oats", null, 1));
            assertEquals(1, library.findAll().size());
        }
        finally {
            Files.deleteIfExists(file);
        }
    }

    private static Recipe recipe(String id, String name, String imageUrl, Integer servings) {
        return new Recipe(id, name,
                List.of(new Ingredient("oats", null, "cup")),
                List.of("Cook."),
                imageUrl,
                servings);
    }
}
