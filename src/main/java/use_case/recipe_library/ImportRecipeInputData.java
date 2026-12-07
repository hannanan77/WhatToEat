package use_case.recipe_library;

/**
 * Identifies the online recipe the user wants to import.
 */
public class ImportRecipeInputData {

    private final String mealId;

    /**
     * Stores the catalogue id of the recipe to import.
     *
     * @param mealId TheMealDB meal id
     */
    public ImportRecipeInputData(String mealId) {
        this.mealId = mealId;
    }

    public String getMealId() {
        return mealId;
    }
}
