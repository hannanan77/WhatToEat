package use_case.weekly_meal_plan;

import java.util.List;

/** Allows the interactor to report results to the presenter. */
public interface WeeklyMealPlanOutputBoundary {
    /** Presents the updated plan after a successful operation. */
    void prepareSuccessView(WeeklyMealPlanOutputData outputData);

    /** Presents a meal-planning error. */
    void prepareFailView(String errorMessage);

    /** Reports a load error to presenters without specialized load handling. */
    default void prepareLoadFailure(String errorMessage) {
        prepareFailView(errorMessage);
    }

    /** Presents the recipes available to the picker when the consumer supports it. */
    default void presentRecipeChoices(List<RecipeChoice> choices) {
        // Assignment-only consumers do not need picker data.
    }
}
