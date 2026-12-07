package use_case.weekly_meal_plan;

import entity.MealPlan;
import java.io.IOException;
import java.time.LocalDate;

/** Stores meal plans by their start date. */
public interface WeeklyMealPlanDataAccessInterface {
    /** Loads the meal plan for the given week start date. */
    MealPlan load(LocalDate weekStartDate) throws IOException;

    /** Persists the supplied weekly meal plan. */
    void save(MealPlan mealPlan) throws IOException;
}
