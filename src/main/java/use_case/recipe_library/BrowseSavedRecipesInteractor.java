package use_case.recipe_library;

import java.io.IOException;

/**
 * Loads the local library. It does not contact TheMealDB.
 */
public class BrowseSavedRecipesInteractor implements BrowseSavedRecipesInputBoundary {

    private final RecipeLibraryDataAccessInterface library;
    private final BrowseSavedRecipesOutputBoundary presenter;

    /**
     * Creates an interactor for the saved collection.
     *
     * @param library saved recipe storage
     * @param presenter collection presentation boundary
     */
    public BrowseSavedRecipesInteractor(RecipeLibraryDataAccessInterface library,
                                        BrowseSavedRecipesOutputBoundary presenter) {
        this.library = library;
        this.presenter = presenter;
    }

    @Override
    public void execute() {
        try {
            presenter.prepareSuccessView(new BrowseSavedRecipesOutputData(library.findAll()));
        } catch (IOException exception) {
            presenter.prepareFailView("Saved recipes could not be read.");
        }
    }
}
