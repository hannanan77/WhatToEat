package use_case.recipe_library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Saved recipes loaded for the collection view.
 */
public class BrowseSavedRecipesOutputData {

    private final List<RecipeLibraryRecord> recipes;

    /**
     * Copies the loaded recipes so later changes to the source are ignored.
     *
     * @param recipes saved recipes in display order
     */
    public BrowseSavedRecipesOutputData(List<RecipeLibraryRecord> recipes) {
        this.recipes = Collections.unmodifiableList(new ArrayList<>(recipes));
    }

    public List<RecipeLibraryRecord> getRecipes() {
        return recipes;
    }
}
