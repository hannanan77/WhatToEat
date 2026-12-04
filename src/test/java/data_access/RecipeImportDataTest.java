package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import data_access.recipe_library.IngredientMeasureParser;
import data_access.recipe_library.LocalRecipeImageCache;
import data_access.recipe_library.TheMealDbRecipeMapper;
import entity.Ingredient;
import entity.Recipe;
import use_case.recipe_library.DuplicateRecipeException;
import use_case.recipe_library.RecipeLibraryRecord;
import use_case.recipe_library.OnlineRecipe;
import use_case.add_recipe.AddRecipeDataAccessInterface;

class RecipeImportDataTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesMissingAndFractionalMeasurements() {
        assertMeasure(null, "unspecified", IngredientMeasureParser.parse(null));
        assertMeasure(null, "unspecified", IngredientMeasureParser.parse("   "));
        assertMeasure(0.75, "cup", IngredientMeasureParser.parse("3/4 cup"));
        assertMeasure(1.5, "tbsp", IngredientMeasureParser.parse("1 1/2 tbsp"));
        assertMeasure(200.0, "g", IngredientMeasureParser.parse("200g"));
        assertMeasure(null, "to taste", IngredientMeasureParser.parse("to taste"));
        assertMeasure(null, "a pinch", IngredientMeasureParser.parse("pinch"));
    }

    @Test
    void parsesUnicodeFractionsWithoutAbsorbingTheWholeNumber() {
        assertMeasure(1.5, "cup", IngredientMeasureParser.parse("1½ cups"));
        assertMeasure(2.25, "tsp", IngredientMeasureParser.parse("2¼ tsp"));
        assertMeasure(0.5, "cup", IngredientMeasureParser.parse("½ cup"));
        assertMeasure(1.5, "cup", IngredientMeasureParser.parse("1 1/2 cups"));
        assertMeasure(null, "a pinch", IngredientMeasureParser.parse("a pinch"));
    }

    @Test
    void normalizesUnitsAndSeparatesPreparationDescriptions() {
        assertParsed(1.0, "g", null, "1 gram");
        assertParsed(1.0, "g", null, "1 grams");
        assertParsed(1.0, "kg", null, "1 kg");
        assertParsed(1.0, "kg", null, "1 kilogram");
        assertParsed(1.0, "mg", null, "1 mg");
        assertParsed(1.0, "mg", null, "1 milligram");
        assertParsed(1.0, "lb", null, "1 pound");
        assertParsed(2.0, "oz", null, "2 ounces");
        assertParsed(250.0, "ml", null, "250 milliliters");
        assertParsed(1.0, "l", null, "1 liter");
        assertParsed(450.0, "g", "Boneless skin", "450 grams Boneless skin");
        assertParsed(2.0, "tbsp", "finely chopped", "2 tablespoons finely chopped");
        assertParsed(5.0, "tbsp", null, "5 tblsp");
        assertParsed(2.0, "tbsp", null, "2 tbs");
        assertParsed(3.0, "clove", "minced", "3 cloves minced");
        assertParsed(2.0, "pc", "diced", "2 pieces diced");
        assertParsed(1.0, "cup", "diced", "1 cup diced");
        assertParsed(0.5, "tsp", "salt", "1/2 teaspoon salt");
        assertParsed(0.5, "kg", null, "0.5 kilograms");
        assertParsed(500.0, "mg", null, "500 milligrams");
        assertParsed(175.0, "g", null, "175g/6oz");
        assertParsed(50.0, "g", null, "50g/1¾oz");
        assertParsed(2.0, "scoop", "heaped", "2 scoops heaped");
    }

    @Test
    void treatsPreparationTextWithoutAUnitAsDescription() {
        assertParsed(3.0, "pc", "finely chopped",
                "3 finely chopped");
        assertParsed(4.0, "pc", "sliced", "4 sliced");
        assertParsed(2.0, "pc", "diced", "2 diced");
        assertParsed(1.0, "pc", "large", "1 large");
        assertParsed(3.0, "pc", "finely sliced", "3 finely sliced");
        assertParsed(4.0, "pc", null, "4");

        assertParsed(450.0, "g", null, "450 grams");
        assertParsed(2.0, "tbsp", null, "2 tbsp");
        assertParsed(0.5, "cup", null, "1/2 cup");
        assertParsed(null, "to taste", null, "to taste");
    }

    @Test
    void mappingUsesPieceWhenPreparationHasNoUnit() throws IOException {
        String json = "{\"meals\":[{"
                + "\"idMeal\":\"2\",\"strMeal\":\"Prepared Garlic\","
                + "\"strInstructions\":\"Cook.\","
                + "\"strIngredient1\":\"Garlic Clove\","
                + "\"strMeasure1\":\"3 finely chopped\"}]}";

        Ingredient ingredient = TheMealDbRecipeMapper.mapSearchResponse(json)
                .get(0).getIngredients().get(0);

        assertEquals(3.0, ingredient.getQuantity());
        assertEquals("pc", ingredient.getUnit());
        assertEquals("Garlic Clove", ingredient.getName());
    }

    @Test
    void legacyUnitsNormalizeWithoutChangingStoredIngredientData() {
        Ingredient legacyMass = new Ingredient("Butter", 75.0, "g/3oz");
        Ingredient legacyTablespoon = new Ingredient("Olive Oil", 5.0, "tblsp");

        assertEquals("g", legacyMass.getNormalizedUnit());
        assertEquals(75.0, legacyMass.getWeightInGrams());
        assertEquals("g/3oz", legacyMass.getUnit());
        assertEquals("tbsp", legacyTablespoon.getNormalizedUnit());
        assertEquals("tblsp", legacyTablespoon.getUnit());
    }

    @Test
    void mappingKeepsIngredientIdentityAndUsesTheCleanUnit() throws IOException {
        String json = "{\"meals\":[{"
                + "\"idMeal\":\"1\",\"strMeal\":\"Chicken\","
                + "\"strInstructions\":\"Cook.\","
                + "\"strIngredient1\":\"Boneless skin Chicken\","
                + "\"strMeasure1\":\"450 grams Boneless skin\"}]}";

        Ingredient ingredient = TheMealDbRecipeMapper.mapSearchResponse(json)
                .get(0).getIngredients().get(0);

        assertEquals("Boneless skin Chicken", ingredient.getName());
        assertEquals(450.0, ingredient.getQuantity());
        assertEquals("g", ingredient.getUnit());
        assertEquals(450.0, ingredient.getWeightInGrams());
    }

    @Test
    void mapsAMealAndSkipsInvalidApiData() throws IOException {
        String json = "{"
                + "\"meals\":["
                + "{"
                + "\"idMeal\":\"52771\","
                + "\"strMeal\":\"Spicy Arrabiata Penne\","
                + "\"strCategory\":\"Vegetarian\","
                + "\"strMealThumb\":\"https://example.com/penne.jpg\","
                + "\"strInstructions\":\"Boil the pasta.\\n\\nToss with sauce.\","
                + "\"strIngredient1\":\"penne\","
                + "\"strMeasure1\":\"1 pound\","
                + "\"strIngredient2\":\"olive oil\","
                + "\"strMeasure2\":\"\","
                + "\"strIngredient3\":\"\","
                + "\"strMeasure3\":\"1 cup\""
                + "},"
                + "{"
                + "\"idMeal\":\"1\","
                + "\"strMeal\":\"Broken meal\","
                + "\"strInstructions\":\"\","
                + "\"strIngredient1\":\"salt\","
                + "\"strMeasure1\":\"1 tsp\""
                + "}"
                + "]}";

        List<OnlineRecipe> recipes = TheMealDbRecipeMapper.mapSearchResponse(json);

        assertEquals(1, recipes.size());
        OnlineRecipe recipe = recipes.get(0);
        assertEquals("52771", recipe.getMealId());
        assertEquals("themealdb-52771", recipe.recipeId());
        assertEquals("Vegetarian", recipe.getCategory());
        assertEquals(List.of("Boil the pasta.", "Toss with sauce."), recipe.getInstructions());
        assertEquals(2, recipe.getIngredients().size());
        assertEquals(1.0, recipe.getIngredients().get(0).getQuantity());
        assertEquals("lb", recipe.getIngredients().get(0).getUnit());
        assertNull(recipe.getIngredients().get(1).getQuantity());
        assertEquals("unspecified", recipe.getIngredients().get(1).getUnit());
        assertTrue(TheMealDbRecipeMapper.mapSearchResponse("{\"meals\":null}").isEmpty());
        assertThrows(IOException.class,
                () -> TheMealDbRecipeMapper.mapSearchResponse("not json"));
        assertTrue(TheMealDbRecipeMapper.mapLookupResponse("{\"meals\":[]}").isEmpty());
        assertThrows(IOException.class, () -> TheMealDbRecipeMapper.mapSearchResponse(null));
        assertThrows(IOException.class, () -> TheMealDbRecipeMapper.mapSearchResponse("  "));
        assertTrue(TheMealDbRecipeMapper.mapSearchResponse("{\"meals\":[null]}").isEmpty());
        assertTrue(TheMealDbRecipeMapper.mapSearchResponse(
                "{\"meals\":[{\"idMeal\":\"1\",\"strMeal\":\"No ingredients\","
                        + "\"strInstructions\":\"Cook.\"}]}").isEmpty());
        assertTrue(TheMealDbRecipeMapper.mapSearchResponse(
                "{\"meals\":[{\"idMeal\":\"1\",\"strInstructions\":\"Cook.\","
                        + "\"strIngredient1\":\"salt\",\"strMeasure1\":\"1 tsp\"}]}").isEmpty());
        assertTrue(TheMealDbRecipeMapper.mapSearchResponse(
                "{\"meals\":[{\"strMeal\":\"No id\",\"strInstructions\":\"Cook.\","
                        + "\"strIngredient1\":\"salt\",\"strMeasure1\":\"1 tsp\"}]}").isEmpty());
        assertEquals("Soup", TheMealDbRecipeMapper.mapLookupResponse(
                "{\"meals\":[{\"idMeal\":\"9\",\"strMeal\":\"Soup\","
                        + "\"strInstructions\":\"Simmer.\","
                        + "\"strIngredient1\":\"broth\",\"strMeasure1\":\"1 cup\","
                        + "\"strMealThumb\":\"null\"}]}").orElseThrow().getName());
    }

    @Test
    void packagingMeasurementsAreNotTreatedAsPieces() throws Exception {
        assertParsed(1.0, "packet", null, "1 packet");
        assertParsed(2.0, "can", null, "2 cans");
        assertParsed(3.0, "bottle", null, "3 bottles");
        assertParsed(1.0, "2g", null, "1 2g");
        assertParsed(2.0, "widget", "bits", "2 widget bits");
        IngredientMeasureParser.parse("1 1/0 cup");
        IngredientMeasureParser.parse("1/0 cup");
        Constructor<IngredientMeasureParser> constructor =
                IngredientMeasureParser.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        constructor.newInstance();
    }

    @Test
    void savesManualAndImportedRecipesAndRejectsADuplicateSource() throws Exception {
        Path file = tempDir.resolve("recipes.json");
        FileRecipeLibraryDataAccess library = new FileRecipeLibraryDataAccess(file);
        AddRecipeDataAccessInterface manualSave = library;
        manualSave.save(new Recipe(
                "local-soup",
                "Vegetable soup",
                List.of(new Ingredient("broth", 500.0, "ml")),
                List.of("Simmer the broth."),
                null,
                4));

        OnlineRecipe imported = new OnlineRecipe(
                "52771",
                "Spicy Arrabiata Penne",
                "Vegetarian",
                "https://example.com/penne.jpg",
                List.of(new Ingredient("penne", 1.0, "pound")),
                List.of("Boil the pasta."));
        library.saveImported(
                imported.toRecipe(tempDir.resolve("penne.jpg").toString()),
                imported.getMealId(),
                imported.getCategory(),
                OnlineRecipe.ATTRIBUTION);

        assertThrows(DuplicateRecipeException.class, () -> library.saveImported(
                imported.toRecipe(null),
                imported.getMealId(),
                imported.getCategory(),
                OnlineRecipe.ATTRIBUTION));

        FileRecipeLibraryDataAccess reloaded = new FileRecipeLibraryDataAccess(file);
        List<RecipeLibraryRecord> recipes = reloaded.findAll();
        assertEquals(2, recipes.size());
        assertEquals("local-soup", recipes.get(0).getRecipe().getId());
        assertNull(recipes.get(0).getSourceId());
        assertEquals("52771", recipes.get(1).getSourceId());
        assertEquals("TheMealDB", recipes.get(1).getSourceName());
        assertEquals(OnlineRecipe.ATTRIBUTION, recipes.get(1).getAttribution());
        assertEquals("Vegetarian", recipes.get(1).getCategory());
        assertTrue(reloaded.existsBySourceId("52771"));
        assertEquals(tempDir.resolve("penne.jpg").toString(),
                recipes.get(1).getRecipe().getImageUrl());
    }

    @Test
    void missingLibraryStartsEmptyAndInvalidLibraryIsNotReplaced() throws Exception {
        Path missing = tempDir.resolve("missing.json");
        FileRecipeLibraryDataAccess emptyLibrary = new FileRecipeLibraryDataAccess(missing);
        assertTrue(emptyLibrary.findAll().isEmpty());
        emptyLibrary.save(new Recipe(
                "local-soup",
                "Vegetable soup",
                List.of(new Ingredient("broth", 500.0, "ml")),
                List.of("Simmer the broth."),
                null,
                4));
        assertEquals(1, emptyLibrary.findAll().size());

        Path broken = tempDir.resolve("broken.json");
        String original = "{\"recipes\":\"invalid\"}";
        Files.writeString(broken, original);
        FileRecipeLibraryDataAccess brokenLibrary = new FileRecipeLibraryDataAccess(broken);
        Recipe recipe = new Recipe(
                "local-soup",
                "Vegetable soup",
                List.of(new Ingredient("broth", 500.0, "ml")),
                List.of("Simmer the broth."),
                null,
                4);
        assertThrows(IOException.class, brokenLibrary::findAll);
        assertThrows(IOException.class, () -> brokenLibrary.save(recipe));
        assertThrows(IOException.class, () -> brokenLibrary.saveImported(
                recipe, "52771", "Dinner", OnlineRecipe.ATTRIBUTION));
        assertEquals(original, Files.readString(broken));
    }

    @Test
    void cachesAnImageForOfflineDisplay() throws IOException {
        Path source = tempDir.resolve("source.png");
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", source.toFile());

        LocalRecipeImageCache cache = new LocalRecipeImageCache(tempDir.resolve("images"));
        String cached = cache.cache("themealdb-52771", source.toString());

        assertTrue(Path.of(cached).toFile().isFile());
        assertTrue(ImageIO.read(Path.of(cached).toFile()) != null);
        assertNull(cache.cache("themealdb-52771", "  "));
    }

    private static void assertMeasure(Double quantity, String unit,
                                      IngredientMeasureParser.ParsedMeasure measure) {
        assertEquals(quantity, measure.getQuantity());
        assertEquals(unit, measure.getUnit());
        assertFalse(measure.getUnit().isBlank());
    }

    private static void assertParsed(Double quantity, String unit, String description,
                                     String originalText) {
        IngredientMeasureParser.ParsedMeasure measure =
                IngredientMeasureParser.parse(originalText);
        assertEquals(quantity, measure.getQuantity());
        assertEquals(unit, measure.getUnit());
        assertEquals(description, measure.getDescription());
        assertEquals(originalText, measure.getOriginalText());
    }
}
