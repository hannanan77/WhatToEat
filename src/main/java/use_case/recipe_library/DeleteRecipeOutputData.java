package use_case.recipe_library;

public class DeleteRecipeOutputData {

    private final String recipeId;

    public DeleteRecipeOutputData(String recipeId) {
        this.recipeId = recipeId;
    }

    public String getRecipeId() {
        return recipeId;
    }
}
