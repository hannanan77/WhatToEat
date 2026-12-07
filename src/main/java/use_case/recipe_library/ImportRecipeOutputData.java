package use_case.recipe_library;

/**
 * Identifies a recipe that was imported into the collection.
 */
public class ImportRecipeOutputData {

    private final String recipeId;
    private final String recipeName;

    /**
     * Stores the id and name of the imported recipe.
     *
     * @param recipeId saved recipe id
     * @param recipeName saved recipe name
     */
    public ImportRecipeOutputData(String recipeId, String recipeName) {
        this.recipeId = recipeId;
        this.recipeName = recipeName;
    }

    public String getRecipeId() {
        return recipeId;
    }

    public String getRecipeName() {
        return recipeName;
    }
}
