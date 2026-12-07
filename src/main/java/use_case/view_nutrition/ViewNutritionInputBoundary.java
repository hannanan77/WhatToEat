package use_case.view_nutrition;

/**
 * Input boundary for the View Recipe Nutrition use case.
 */
public interface ViewNutritionInputBoundary {

    /**
     * Calculates the available nutrition for the selected recipe.
     *
     * @param inputData recipe and request identifier for the calculation
     */
    void execute(ViewNutritionInputData inputData);
}
