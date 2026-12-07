package interface_adapter.recipe_library;

import entity.Recipe;
import java.util.function.Consumer;

/**
 * Loads one selected recipe. Callers must be able to ignore a late response.
 * Both callbacks run on the Swing event dispatch thread.
 */
@FunctionalInterface
public interface RecipeSelectionResolver {

    /**
     * Loads the recipe for the current selection.
     *
     * @param recipeId display id of a saved recipe; unused when a meal id is present
     * @param externalMealId TheMealDB meal id, or null for a collection recipe
     * @param onSuccess receives the complete recipe
     * @param onFailure receives a short message and no recipe
     */
    void resolve(String recipeId,
                 String externalMealId,
                 Consumer<Recipe> onSuccess,
                 Consumer<String> onFailure);
}
