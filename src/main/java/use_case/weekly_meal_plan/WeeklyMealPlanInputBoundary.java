package use_case.weekly_meal_plan;

import java.io.IOException;

/** Defines the operations available to the controller. */
public interface WeeklyMealPlanInputBoundary {
    /** Assigns or replaces a recipe in the requested meal slot. */
    void addEntry(WeeklyMealPlanInputData inputData);

    /** Loads the assignments for the selected week. */
    void loadPlan();

    /** Saves the current assignments for the selected week. */
    void savePlan();

    /** Clears the assignments for the selected week. */
    void clearPlan();

    /** Loads saved recipe choices for the meal picker. */
    void loadRecipeChoices() throws IOException;
}
