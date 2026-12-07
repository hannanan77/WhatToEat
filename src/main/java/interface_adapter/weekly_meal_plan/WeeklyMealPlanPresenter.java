package interface_adapter.weekly_meal_plan;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import use_case.weekly_meal_plan.RecipeChoice;
import use_case.weekly_meal_plan.WeeklyMealPlanOutputBoundary;
import use_case.weekly_meal_plan.WeeklyMealPlanOutputData;

/** Updates the view model with use case results. */
public class WeeklyMealPlanPresenter
        implements WeeklyMealPlanOutputBoundary {

    private final WeeklyMealPlanViewModel viewModel;

    /** Creates a presenter that updates the weekly calendar model. */
    public WeeklyMealPlanPresenter(
            WeeklyMealPlanViewModel viewModel) {
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(
            WeeklyMealPlanOutputData outputData) {
        viewModel.showSuccess(outputData.getEntries(), outputData.getAssignments(),
                outputData.getMessage());
    }

    @Override
    public void presentRecipeChoices(List<RecipeChoice> choices) {
        Map<String, String> names = new HashMap<>();
        Map<String, String> images = new HashMap<>();
        for (RecipeChoice choice : choices) {
            names.put(choice.id, choice.name);
            if (!choice.imageLocation.isBlank()) {
                images.put(choice.id, choice.imageLocation);
            }
        }
        viewModel.showRecipeChoices(names, images);
    }

    @Override
    public void prepareLoadFailure(String errorMessage) {
        viewModel.showLoadFailure(errorMessage);
    }

    @Override
    public void prepareFailView(String errorMessage) {
        viewModel.showError(errorMessage);
    }
}
