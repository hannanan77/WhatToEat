package use_case.recipe_library;

import java.io.IOException;

/**
 * Removes one saved recipe from the local collection.
 */
public class DeleteRecipeInteractor implements DeleteRecipeInputBoundary {

    static final String FAILURE = "Could not delete the recipe.";

    private final RecipeLibraryDataAccessInterface library;
    private final DeleteRecipeOutputBoundary presenter;

    /**
     * Creates an interactor that deletes one saved recipe.
     *
     * @param library saved recipe storage
     * @param presenter deletion presentation boundary
     */
    public DeleteRecipeInteractor(RecipeLibraryDataAccessInterface library,
                                  DeleteRecipeOutputBoundary presenter) {
        this.library = library;
        this.presenter = presenter;
    }

    @Override
    public void execute(DeleteRecipeInputData inputData) {
        String recipeId = inputData == null ? null : inputData.getRecipeId();
        if (recipeId == null || recipeId.isBlank()) {
            presenter.prepareFailView(FAILURE);
            return;
        }

        try {
            library.delete(recipeId.trim());
            presenter.prepareSuccessView(new DeleteRecipeOutputData(recipeId.trim()));
        } catch (IOException exception) {
            presenter.prepareFailView(FAILURE);
        }
    }
}
