package interface_adapter.weekly_meal_plan;

import java.io.IOException;
import use_case.weekly_meal_plan.WeeklyMealPlanInputBoundary;
import use_case.weekly_meal_plan.WeeklyMealPlanInputData;

/** Passes meal assignment input from the view to the use case. */
public class WeeklyMealPlanController {
    private final WeeklyMealPlanInputBoundary interactor;

    /** Creates a controller for meal assignment operations. */
    public WeeklyMealPlanController(
            WeeklyMealPlanInputBoundary interactor) {
        this.interactor = interactor;
    }

    /** Requests the saved recipes for the meal picker. */
    public void loadRecipeChoices() throws IOException {
        interactor.loadRecipeChoices();
    }

    /** Loads the assignments for the selected week. */
    public void loadPlan() {
        interactor.loadPlan();
    }

    /** Clears the assignments for the selected week. */
    public void clearPlan() {
        interactor.clearPlan();
    }

    /** Saves the assignments for the selected week. */
    public void savePlan() {
        interactor.savePlan();
    }

    /** Assigns or replaces a recipe in the given meal slot. */
    public void addEntry(
            String date, String mealType, String recipeId) {
        WeeklyMealPlanInputData inputData =
                new WeeklyMealPlanInputData(date, mealType, recipeId);

        interactor.addEntry(inputData);
    }
}
