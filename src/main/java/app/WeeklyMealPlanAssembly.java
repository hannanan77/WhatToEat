package app;

import data_access.FileRecipeLibraryDataAccess;
import data_access.FileWeeklyMealPlanDataAccess;
import data_access.PreferencesWeekVisibilityStore;
import data_access.SavedRecipeChoices;
import entity.MealPlan;
import interface_adapter.manage_weeks.ManageWeeksController;
import interface_adapter.manage_weeks.ManageWeeksPresenter;
import interface_adapter.manage_weeks.ManageWeeksViewModel;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanController;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanPresenter;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanViewModel;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import use_case.manage_weeks.ManageWeeksInteractor;
import use_case.weekly_meal_plan.WeeklyMealPlanInteractor;
import view.WeeklyMealPlanView;
import view.WeeklyPlannerView;

/** Wires the production weekly planner and its two use cases. */
public final class WeeklyMealPlanAssembly {
    private WeeklyMealPlanAssembly() {
    }

    /** Builds the weekly planner with local storage and recipe navigation. */
    public static WeeklyPlannerView createPlanner(Consumer<String> openRecipe) {
        Path recipeFile = FileRecipeLibraryDataAccess.defaultFile();
        FileWeeklyMealPlanDataAccess plans =
                new FileWeeklyMealPlanDataAccess(recipeFile.resolveSibling("meal-plans"));
        SavedRecipeChoices choices = new SavedRecipeChoices(recipeFile);
        // Preserve the original /app/weeks Preferences node.
        PreferencesWeekVisibilityStore visibility = new PreferencesWeekVisibilityStore(
                Preferences.userNodeForPackage(WeeklyMealPlanAssembly.class).node("weeks"));
        ManageWeeksViewModel model = new ManageWeeksViewModel();
        ManageWeeksController controller = new ManageWeeksController(
                new ManageWeeksInteractor(plans, visibility,
                    new ManageWeeksPresenter(model), LocalDate::now));
        WeeklyPlannerView view = new WeeklyPlannerView(controller, model,
                week -> createView(week, choices, plans, openRecipe));
        controller.load();
        return view;
    }

    private static WeeklyMealPlanView createView(LocalDate weekStartDate,
                                                SavedRecipeChoices collection,
                                                FileWeeklyMealPlanDataAccess storage,
                                                Consumer<String> openRecipe) {
        MealPlan mealPlan = new MealPlan(weekStartDate);

        WeeklyMealPlanViewModel viewModel =
                new WeeklyMealPlanViewModel();

        WeeklyMealPlanPresenter presenter =
                new WeeklyMealPlanPresenter(viewModel);

        WeeklyMealPlanInteractor interactor =
                new WeeklyMealPlanInteractor(mealPlan, presenter, storage, collection);

        WeeklyMealPlanController controller =
                new WeeklyMealPlanController(interactor);

        WeeklyMealPlanView view = new WeeklyMealPlanView(
                controller, viewModel, weekStartDate, openRecipe);
        controller.loadPlan();
        return view;
    }
}
