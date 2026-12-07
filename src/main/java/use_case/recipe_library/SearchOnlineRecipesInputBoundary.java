package use_case.recipe_library;

/**
 * Input boundary for searching the online recipe catalogue.
 */
public interface SearchOnlineRecipesInputBoundary {

    /**
     * Searches for recipes matching the input.
     *
     * @param inputData search text
     */
    void execute(SearchOnlineRecipesInputData inputData);
}
