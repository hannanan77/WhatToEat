package use_case.recipe_library;

public class DeleteRecipeInputData {

    private final String recipeId;

    public DeleteRecipeInputData(String recipeId) {
        this.recipeId = recipeId;
    }

    public String getRecipeId() {
        return recipeId;
    }
}
