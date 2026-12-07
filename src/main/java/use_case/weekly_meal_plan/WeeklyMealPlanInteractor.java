package use_case.weekly_meal_plan;

import entity.MealPlan;
import entity.MealPlanEntry;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Manages the current weekly meal plan and its saved copy. */
public class WeeklyMealPlanInteractor
        implements WeeklyMealPlanInputBoundary {

    private static final String LOAD_FAILURE =
            "Could not load the weekly meal plan. Retry loading before editing or saving.";

    private MealPlan mealPlan;
    private boolean loadFailed;
    private final WeeklyMealPlanDataAccessInterface dataAccess;
    private final WeeklyMealPlanOutputBoundary presenter;
    private final RecipeChoiceReader recipeChoices;

    /** Creates a planner that keeps assignments in memory. */
    public WeeklyMealPlanInteractor(
            MealPlan mealPlan,
            WeeklyMealPlanOutputBoundary presenter) {
        this(mealPlan, presenter, null);
    }

    /** Creates a planner with storage and an empty recipe picker. */
    public WeeklyMealPlanInteractor(
            MealPlan mealPlan,
            WeeklyMealPlanOutputBoundary presenter,
            WeeklyMealPlanDataAccessInterface dataAccess) {
        this(mealPlan, presenter, dataAccess, List::of);
    }

    /** Creates a planner with the supplied storage and recipe reader. */
    public WeeklyMealPlanInteractor(MealPlan mealPlan, WeeklyMealPlanOutputBoundary presenter,
                                    WeeklyMealPlanDataAccessInterface dataAccess,
                                    RecipeChoiceReader recipeChoices) {
        this.recipeChoices = recipeChoices;
        this.mealPlan = dataAccess == null ? mealPlan : copyOf(mealPlan);
        this.dataAccess = dataAccess;
        this.presenter = presenter;
    }

    @Override
    public void loadRecipeChoices() throws IOException {
        presenter.presentRecipeChoices(recipeChoices.load());
    }

    @Override
    public void addEntry(WeeklyMealPlanInputData inputData) {
        if (loadFailed) {
            presenter.prepareLoadFailure(LOAD_FAILURE);
            return;
        }
        if (inputData == null || inputData.getDate() == null) {
            presenter.prepareFailView("Please enter a meal date.");
            return;
        }

        if (inputData.getRecipeId() == null || inputData.getRecipeId().isBlank()) {
            presenter.prepareFailView("Please select a recipe.");
            return;
        }

        MealPlan updated = dataAccess == null ? mealPlan : copyOf(mealPlan);
        String message;
        try {
            LocalDate date = LocalDate.parse(
                    inputData.getDate().trim());

            MealPlanEntry entry = new MealPlanEntry(
                    date,
                    inputData.getMealType(),
                    inputData.getRecipeId());

            if (updated.getEntry(date, entry.getMealType()) == null) {
                updated.addEntry(entry);
                message = "Meal assignment added.";
            } else {
                updated.replaceEntry(entry);
                message = "Meal assignment replaced.";
            }
        } catch (DateTimeParseException exception) {
            presenter.prepareFailView(
                    "Please enter a valid date in YYYY-MM-DD format.");
            return;
        } catch (IllegalArgumentException exception) {
            presenter.prepareFailView(exception.getMessage());
            return;
        }

        if (dataAccess == null) {
            presentPlan(message);
        } else {
            persistPlan(updated, message + " Saved.",
                    "Could not save the meal assignment. Try again.");
        }
    }

    @Override
    public void clearPlan() {
        if (loadFailed) {
            presenter.prepareLoadFailure(LOAD_FAILURE);
            return;
        }
        MealPlan empty = new MealPlan(mealPlan.getWeekStartDate());
        if (dataAccess == null) {
            mealPlan = empty;
            presentPlan("Weekly plan cleared.");
        } else {
            persistPlan(empty, "Weekly plan cleared and saved.",
                "Could not save the cleared week. Try again.");
        }
    }

    @Override
    public void loadPlan() {
        if (dataAccess == null) {
            presentPlan("");
            return;
        }
        try {
            mealPlan = copyOf(dataAccess.load(mealPlan.getWeekStartDate()));
            loadFailed = false;
            presentPlan("");
        } catch (IOException exception) {
            loadFailed = true;
            presenter.prepareLoadFailure(LOAD_FAILURE);
        }
    }

    @Override
    public void savePlan() {
        if (dataAccess == null) {
            presenter.prepareFailView("Meal plan storage is unavailable.");
            return;
        }
        if (loadFailed) {
            presenter.prepareLoadFailure(LOAD_FAILURE);
            return;
        }
        persistPlan(mealPlan, "Weekly meal plan saved.", "Could not save the weekly meal plan.");
    }

    private void persistPlan(MealPlan candidate, String successMessage, String failureMessage) {
        try {
            dataAccess.save(copyOf(candidate));
        } catch (IOException exception) {
            presenter.prepareFailView(failureMessage);
            return;
        }
        mealPlan = candidate;
        presentPlan(successMessage);
    }

    private static MealPlan copyOf(MealPlan plan) {
        MealPlan copy = new MealPlan(plan.getWeekStartDate());
        plan.getEntries().forEach(copy::addEntry);
        return copy;
    }

    private void presentPlan(String message) {
        List<MealPlanEntry> assignments = new ArrayList<>(mealPlan.getEntries());
        assignments.sort(Comparator.comparing(MealPlanEntry::getDate)
                .thenComparingInt(entry -> List.of("Breakfast", "Lunch", "Dinner")
                        .indexOf(entry.getMealType())));
        List<String> entries = new ArrayList<>();
        for (MealPlanEntry entry : assignments) {
            entries.add(
                    entry.getDate() + " | "
                            + entry.getMealType() + " | "
                            + entry.getRecipeId());
        }

        presenter.prepareSuccessView(
                new WeeklyMealPlanOutputData(entries, assignments, message));
    }
}
