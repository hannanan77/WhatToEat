package use_case.view_nutrition;

import entity.Recipe;

/**
 * Input data for viewing the nutrition of a selected recipe.
 */
public class ViewNutritionInputData {

    private final long requestId;
    private final Recipe recipe;

    /**
     * Creates a nutrition request with the default request identifier.
     *
     * @param recipe recipe selected for nutrition lookup, or null if unavailable
     */
    public ViewNutritionInputData(Recipe recipe) {
        this(0L, recipe);
    }

    /**
     * Creates a nutrition request tied to a specific display update.
     *
     * @param requestId identifier of the nutrition request
     * @param recipe recipe selected for nutrition lookup, or null if unavailable
     */
    public ViewNutritionInputData(long requestId, Recipe recipe) {
        this.requestId = requestId;
        this.recipe = recipe;
    }

    public long getRequestId() {
        return requestId;
    }

    public Recipe getRecipe() {
        return recipe;
    }
}
