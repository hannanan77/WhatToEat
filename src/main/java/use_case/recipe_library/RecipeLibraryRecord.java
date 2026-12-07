package use_case.recipe_library;

import entity.Recipe;

/**
 * A saved recipe plus the source details that the Recipe entity does not store.
 */
public final class RecipeLibraryRecord {

    private final Recipe recipe;
    private final String category;
    private final String sourceId;
    private final String sourceName;
    private final String attribution;

    /**
     * Stores a saved recipe and the source details kept beside it.
     *
     * @param recipe saved recipe
     * @param category recipe category, which may be blank
     * @param sourceId catalogue id, or blank for a user-written recipe
     * @param sourceName catalogue name, or blank for a user-written recipe
     * @param attribution credit text, or blank when none is stored
     */
    public RecipeLibraryRecord(Recipe recipe,
                               String category,
                               String sourceId,
                               String sourceName,
                               String attribution) {
        this.recipe = recipe;
        this.category = category;
        this.sourceId = sourceId;
        this.sourceName = sourceName;
        this.attribution = attribution;
    }

    public Recipe getRecipe() {
        return recipe;
    }

    public String getCategory() {
        return category;
    }

    public String getSourceId() {
        return sourceId;
    }

    public String getSourceName() {
        return sourceName;
    }

    public String getAttribution() {
        return attribution;
    }
}
