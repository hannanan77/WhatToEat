package use_case.weekly_meal_plan;

import java.util.List;

/** Allows the interactor to report results to the presenter. */
public interface WeeklyMealPlanOutputBoundary {
    void prepareSuccessView(WeeklyMealPlanOutputData outputData);

    void prepareFailView(String errorMessage);

    default void prepareLoadFailure(String errorMessage) {
        prepareFailView(errorMessage);
    }

    default void presentRecipeChoices(List<RecipeChoice> choices) {
        // Assignment-only consumers do not need picker data.
    }
}
