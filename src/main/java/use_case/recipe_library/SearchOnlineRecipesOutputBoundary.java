package use_case.recipe_library;

/**
 * Output boundary for an online recipe search.
 */
public interface SearchOnlineRecipesOutputBoundary {

    /**
     * Presents the recipes that matched the search.
     *
     * @param outputData search query and matches
     */
    void prepareSuccessView(SearchOnlineRecipesOutputData outputData);

    /**
     * Presents a failure to search the catalogue.
     *
     * @param errorMessage message for the user
     */
    void prepareFailView(String errorMessage);
}
