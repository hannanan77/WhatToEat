package use_case.recipe_library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import entity.Ingredient;
import entity.Recipe;

/**
 * A recipe returned by TheMealDB before the user chooses to import it.
 */
public final class OnlineRecipe {

    private static final String IMPORTED_RECIPE_PREFIX = "themealdb-";

    public static final String SOURCE_NAME = "TheMealDB";
    public static final String ATTRIBUTION =
            "Recipe data from TheMealDB (https://www.themealdb.com).";

    private final String mealId;
    private final String name;
    private final String category;
    private final String remoteImageUrl;
    private final List<Ingredient> ingredients;
    private final List<String> instructions;

    public OnlineRecipe(String mealId,
                        String name,
                        String category,
                        String remoteImageUrl,
                        List<Ingredient> ingredients,
                        List<String> instructions) {
        this.mealId = mealId;
        this.name = name;
        this.category = category;
        this.remoteImageUrl = remoteImageUrl;
        this.ingredients = Collections.unmodifiableList(new ArrayList<>(ingredients));
        this.instructions = Collections.unmodifiableList(new ArrayList<>(instructions));
    }

    public String getMealId() {
        return mealId;
    }

    public String getName() {
        return name;
    }

    public String getCategory() {
        return category;
    }

    public String getRemoteImageUrl() {
        return remoteImageUrl;
    }

    public List<Ingredient> getIngredients() {
        return ingredients;
    }

    public List<String> getInstructions() {
        return instructions;
    }

    /**
     * Id stored for an imported meal. Selection uses this to find the saved copy.
     */
    public static String idForMeal(String mealId) {
        return IMPORTED_RECIPE_PREFIX + mealId;
    }

    public static boolean isImportedRecipeId(String recipeId) {
        return recipeId != null && recipeId.startsWith(IMPORTED_RECIPE_PREFIX);
    }

    public String recipeId() {
        return idForMeal(mealId);
    }

    /**
     * Builds the entity that will be stored after an explicit import.
     * TheMealDB does not provide a serving count.
     */
    public Recipe toRecipe(String imageUrl) {
        return new Recipe(recipeId(), name, ingredients, instructions, imageUrl, null);
    }
}
