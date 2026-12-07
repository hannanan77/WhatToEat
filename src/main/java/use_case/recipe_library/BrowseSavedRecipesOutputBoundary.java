package use_case.recipe_library;

/**
 * Output boundary for the saved recipe collection.
 */
public interface BrowseSavedRecipesOutputBoundary {

    /**
     * Presents the recipes that were loaded.
     *
     * @param outputData saved recipes to display
     */
    void prepareSuccessView(BrowseSavedRecipesOutputData outputData);

    /**
     * Presents a failure to load the collection.
     *
     * @param errorMessage message for the user
     */
    void prepareFailView(String errorMessage);
}
