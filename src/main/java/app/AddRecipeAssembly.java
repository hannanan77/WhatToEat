package app;

import interface_adapter.add_recipe.AddRecipeController;
import interface_adapter.add_recipe.AddRecipePresenter;
import interface_adapter.add_recipe.AddRecipeViewModel;
import use_case.add_recipe.AddRecipeDataAccessInterface;
import use_case.add_recipe.AddRecipeInteractor;
import view.AddRecipeView;

import javax.swing.SwingUtilities;

/**
 * Creates and connects the components for the Add Recipe use case.
 */
public final class AddRecipeAssembly {

  private AddRecipeAssembly() {
  }

  /**
   * Creates an Add Recipe view using the supplied storage.
   *
   * @param recipeStore the storage used to save recipes
   * @param onRecipeSaved the action to run after a successful save
   * @return the connected Add Recipe view
   */
  public static AddRecipeView createView(
      AddRecipeDataAccessInterface recipeStore,
      Runnable onRecipeSaved) {

    AddRecipeViewModel viewModel = new AddRecipeViewModel();
    AddRecipePresenter presenter = new AddRecipePresenter(viewModel);
    AddRecipeInteractor interactor =
        new AddRecipeInteractor(recipeStore, presenter);
    AddRecipeController controller = new AddRecipeController(interactor);

    AddRecipeView view = new AddRecipeView(viewModel);
    view.setController(controller);

    viewModel.addPropertyChangeListener(event -> {
      if (viewModel.isSuccessful()) {
        SwingUtilities.invokeLater(onRecipeSaved);
      }
    });

    return view;
  }
}