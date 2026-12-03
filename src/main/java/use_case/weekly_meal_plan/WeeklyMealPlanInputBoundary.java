package use_case.weekly_meal_plan;

import java.io.IOException;

/** Defines the operations available to the controller. */
public interface WeeklyMealPlanInputBoundary {
    void addEntry(WeeklyMealPlanInputData inputData);

    void loadPlan();

    void savePlan();

    void clearPlan();

    void loadRecipeChoices() throws IOException;
}
