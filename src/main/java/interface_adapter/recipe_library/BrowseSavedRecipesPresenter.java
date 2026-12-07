package interface_adapter.recipe_library;

import entity.Recipe;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import use_case.recipe_library.BrowseSavedRecipesOutputBoundary;
import use_case.recipe_library.BrowseSavedRecipesOutputData;
import use_case.recipe_library.RecipeLibraryRecord;

/**
 * Presents the saved collection on the Swing thread.
 */
public class BrowseSavedRecipesPresenter implements BrowseSavedRecipesOutputBoundary {

    private final RecipeBrowserViewModel viewModel;

    /**
     * Creates a presenter that updates the shared browser state.
     *
     * @param viewModel state shown by the recipe browser
     */
    public BrowseSavedRecipesPresenter(RecipeBrowserViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(BrowseSavedRecipesOutputData outputData) {
        List<RecipeDisplayData> recipes = new ArrayList<>();
        for (RecipeLibraryRecord record : outputData.getRecipes()) {
            recipes.add(toDisplayData(record));
        }
        String status = recipes.isEmpty()
                ? "Your collection is empty. Search TheMealDB to import a recipe."
                : recipes.size() + " saved recipe" + (recipes.size() == 1 ? "" : "s") + ".";
        publish(recipes, status);
    }

    @Override
    public void prepareFailView(String errorMessage) {
        Runnable update = () -> viewModel.setStatus(errorMessage);
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }

    private RecipeDisplayData toDisplayData(RecipeLibraryRecord record) {
        Recipe recipe = record.getRecipe();
        return new RecipeDisplayData(
                recipe.getId(),
                recipe.getName(),
                record.getCategory(),
                recipe.getServings(),
                recipe.getImageUrl(),
                IngredientText.lines(recipe.getIngredients()),
                recipe.getInstructions(),
                record.getAttribution(),
                null,
                false);
    }

    private void publish(List<RecipeDisplayData> recipes, String status) {
        Runnable update = () -> viewModel.setRecipes(recipes, status);
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }
}
