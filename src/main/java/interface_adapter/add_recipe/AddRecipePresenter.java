package interface_adapter.add_recipe;

import java.util.Objects;
import use_case.add_recipe.AddRecipeOutputBoundary;
import use_case.add_recipe.AddRecipeOutputData;

/**
 * Converts use case results into information for the view.
 */
public class AddRecipePresenter implements AddRecipeOutputBoundary {

    private final AddRecipeViewModel viewModel;

    /**
     * Creates a presenter that updates the given view model.
     *
     * @param viewModel the view model for the Add Recipe view
     */
    public AddRecipePresenter(AddRecipeViewModel viewModel) {
        this.viewModel = Objects.requireNonNull(viewModel);
    }

    @Override
    public void prepareSuccessView(AddRecipeOutputData outputData) {
        String message =
                "Recipe saved: " + outputData.getRecipeName();

        viewModel.showResult(message, true);
    }

    @Override
    public void prepareFailView(String errorMessage) {
        viewModel.showResult(errorMessage, false);
    }
}