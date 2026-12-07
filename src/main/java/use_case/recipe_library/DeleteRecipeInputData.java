package use_case.recipe_library;

/**
 * Identifies the saved recipe the user wants to delete.
 */
public class DeleteRecipeInputData {

    private final String recipeId;

    /**
     * Stores the id of the recipe to delete.
     *
     * @param recipeId saved recipe id
     */
    public DeleteRecipeInputData(String recipeId) {
        this.recipeId = recipeId;
    }

    public String getRecipeId() {
        return recipeId;
    }
}
