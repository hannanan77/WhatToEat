package use_case.weekly_meal_plan;

import entity.MealPlan;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class WeeklyMealPlanInteractorTest {
    private final MealPlan mealPlan = new MealPlan(LocalDate.of(2026, 11, 23));

    private boolean presenterCalled;

    @Test
    void addsDinnerAndPresentsUpdatedPlan() {
        WeeklyMealPlanInteractor interactor = new WeeklyMealPlanInteractor(
                mealPlan, new WeeklyMealPlanOutputBoundary() {
                    @Override
                    public void prepareSuccessView(WeeklyMealPlanOutputData outputData) {
                        presenterCalled = true;
                        assertEquals(List.of("2026-11-25 | Dinner | recipe-1"),
                                outputData.getEntries());
                    }

                    @Override
                    public void prepareFailView(String errorMessage) {
                        fail(errorMessage);
                    }
                });

        interactor.addEntry(new WeeklyMealPlanInputData("2026-11-25", "Dinner", "recipe-1"));

        assertTrue(presenterCalled);
        assertEquals(1, mealPlan.getEntries().size());
        assertEquals("recipe-1",
                mealPlan.getEntry(LocalDate.of(2026, 11, 25), "Dinner").getRecipeId());
    }

    @Test
    void rejectsInvalidDateWithoutChangingPlan() {
        WeeklyMealPlanInteractor interactor = new WeeklyMealPlanInteractor(
                mealPlan, new WeeklyMealPlanOutputBoundary() {
                    @Override
                    public void prepareSuccessView(WeeklyMealPlanOutputData outputData) {
                        fail("An invalid date should not produce a success response.");
                    }

                    @Override
                    public void prepareFailView(String errorMessage) {
                        presenterCalled = true;
                        assertEquals("Please enter a valid date in YYYY-MM-DD format.",
                                errorMessage);
                    }
                });

        interactor.addEntry(new WeeklyMealPlanInputData("11/25/2026", "Dinner", "recipe-1"));

        assertTrue(presenterCalled);
        assertTrue(mealPlan.getEntries().isEmpty());
    }

    @Test
    void assignmentOnlyPresenterIgnoresRecipeChoicesAndReportsLoadErrors() throws IOException {
        List<String> errors = new ArrayList<>();
        WeeklyMealPlanOutputBoundary presenter = new WeeklyMealPlanOutputBoundary() {
            @Override
            public void prepareSuccessView(WeeklyMealPlanOutputData outputData) {
                fail("Neither operation should present an updated plan.");
            }

            @Override
            public void prepareFailView(String errorMessage) {
                errors.add(errorMessage);
            }
        };
        WeeklyMealPlanDataAccessInterface unavailableStorage = new WeeklyMealPlanDataAccessInterface() {
            @Override
            public MealPlan load(LocalDate weekStartDate) throws IOException {
                throw new IOException("Storage unavailable");
            }

            @Override
            public void save(MealPlan plan) {
                fail("Neither operation should save the plan.");
            }
        };
        WeeklyMealPlanInteractor interactor = new WeeklyMealPlanInteractor(
                mealPlan, presenter, unavailableStorage,
                () -> List.of(new RecipeChoice("recipe-1", "Soup", null)));

        interactor.loadRecipeChoices();
        assertTrue(errors.isEmpty());

        interactor.loadPlan();
        assertEquals(List.of(
                "Could not load the weekly meal plan. Retry loading before editing or saving."),
                errors);
    }
}
