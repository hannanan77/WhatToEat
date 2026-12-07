package use_case.recipe_library;



/**
 * One online search result and whether it is already saved.
 */
public class OnlineRecipeMatch {

    private final OnlineRecipe recipe;
    private final boolean alreadyImported;

    /**
     * Stores a search result and its import state.
     *
     * @param recipe online recipe
     * @param alreadyImported whether the collection already contains it
     */
    public OnlineRecipeMatch(OnlineRecipe recipe, boolean alreadyImported) {
        this.recipe = recipe;
        this.alreadyImported = alreadyImported;
    }

    public OnlineRecipe getRecipe() {
        return recipe;
    }

    public boolean isAlreadyImported() {
        return alreadyImported;
    }
}
