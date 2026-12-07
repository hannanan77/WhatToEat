package use_case.recipe_library;

/**
 * Raised when an online recipe has already been imported.
 */
public class DuplicateRecipeException extends Exception {

    /**
     * Reports that the recipe is already in the collection.
     *
     * @param message explanation for the caller
     */
    public DuplicateRecipeException(String message) {
        super(message);
    }
}
