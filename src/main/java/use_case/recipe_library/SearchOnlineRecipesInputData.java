package use_case.recipe_library;

/**
 * Holds the recipe name entered for an online search.
 */
public class SearchOnlineRecipesInputData {

    private final String query;

    /**
     * Stores the search text.
     *
     * @param query recipe name to search for
     */
    public SearchOnlineRecipesInputData(String query) {
        this.query = query;
    }

    public String getQuery() {
        return query;
    }
}
