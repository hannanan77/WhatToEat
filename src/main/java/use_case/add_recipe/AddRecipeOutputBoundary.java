package use_case.add_recipe;

/**
 * Defines how the add recipe use case reports its result.
 */
public interface AddRecipeOutputBoundary {

    /**
     * Reports that the recipe was saved.
     *
     * @param outputData information about the saved recipe
     */
    void prepareSuccessView(AddRecipeOutputData outputData);

    /**
     * Reports that the recipe could not be saved.
     *
     * @param errorMessage the reason for the failure
     */
    void prepareFailView(String errorMessage);
}