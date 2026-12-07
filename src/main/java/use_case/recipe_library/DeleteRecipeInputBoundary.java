package use_case.recipe_library;

/**
 * Input boundary for deleting one saved recipe.
 */
public interface DeleteRecipeInputBoundary {

    /**
     * Deletes the recipe identified by the input.
     *
     * @param inputData recipe to delete
     */
    void execute(DeleteRecipeInputData inputData);
}
