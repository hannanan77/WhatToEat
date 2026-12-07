package use_case.recipe_library;

/**
 * Output boundary for importing an online recipe.
 */
public interface ImportRecipeOutputBoundary {

    /**
     * Presents a recipe that was saved.
     *
     * @param outputData saved recipe id and name
     */
    void prepareSuccessView(ImportRecipeOutputData outputData);

    /**
     * Presents a failure to import the recipe.
     *
     * @param errorMessage message for the user
     */
    void prepareFailView(String errorMessage);
}
