package use_case.recipe_library;

/**
 * Output boundary for deleting a saved recipe.
 */
public interface DeleteRecipeOutputBoundary {

    /**
     * Presents a completed deletion.
     *
     * @param outputData deleted recipe id
     */
    void prepareSuccessView(DeleteRecipeOutputData outputData);

    /**
     * Presents a failure to delete the recipe.
     *
     * @param errorMessage message for the user
     */
    void prepareFailView(String errorMessage);
}
