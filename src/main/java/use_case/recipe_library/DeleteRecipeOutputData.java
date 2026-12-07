package use_case.recipe_library;

/**
 * Identifies a recipe that was deleted.
 */
public class DeleteRecipeOutputData {

    private final String recipeId;

    /**
     * Stores the id of the deleted recipe.
     *
     * @param recipeId deleted recipe id
     */
    public DeleteRecipeOutputData(String recipeId) {
        this.recipeId = recipeId;
    }

    public String getRecipeId() {
        return recipeId;
    }
}
