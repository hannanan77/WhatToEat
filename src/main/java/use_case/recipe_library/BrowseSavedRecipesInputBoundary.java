package use_case.recipe_library;

/**
 * Input boundary for loading the saved recipe collection.
 */
public interface BrowseSavedRecipesInputBoundary {

    /**
     * Loads the saved recipes and sends them to the presenter.
     */
    void execute();
}
