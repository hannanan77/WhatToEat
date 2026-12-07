package use_case.add_recipe;

/**
 * Defines how to start the add recipe use case.
 */
public interface AddRecipeInputBoundary {

    /**
     * Runs the Add Recipe use case.
     *
     * @param inputData the submitted recipe information
     */
    void execute(AddRecipeInputData inputData);
}