package use_case.recipe_library;

/**
 * Input boundary for saving a previewed online recipe.
 */
public interface ImportRecipeInputBoundary {

    /**
     * Imports the recipe identified by the input.
     *
     * @param inputData online recipe to save
     */
    void execute(ImportRecipeInputData inputData);
}
