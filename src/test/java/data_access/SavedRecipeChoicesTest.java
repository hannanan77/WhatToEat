package data_access;

import entity.MealPlan;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanController;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanPresenter;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import use_case.weekly_meal_plan.WeeklyMealPlanInteractor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SavedRecipeChoicesTest {
    @TempDir
    Path directory;

    @Test
    void refreshesNamesAndImagesTogetherAndKeepsLastSnapshotOnReadFailure() throws Exception {
        Path file = directory.resolve("recipes.json");
        WeeklyMealPlanViewModel model = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController controller = new WeeklyMealPlanController(new WeeklyMealPlanInteractor(
                new MealPlan(LocalDate.of(2026, 11, 23)), new WeeklyMealPlanPresenter(model),
                new FileWeeklyMealPlanDataAccess(directory), new SavedRecipeChoices(file)));
        controller.loadRecipeChoices();
        assertEquals(Map.of(), model.getRecipeNames());

        Files.writeString(file, "{\"recipes\":[{\"id\":\"soup\",\"name\":\"Soup\"},"
                + "{\"id\":\"soup\",\"name\":\"Duplicate\",\"imageUrl\":\"image.png\"},"
                + "{\"id\":\"pasta\",\"name\":\"Pasta\"}]}");
        controller.loadRecipeChoices();
        assertEquals(Map.of("soup", "Soup", "pasta", "Pasta"), model.getRecipeNames());
        assertEquals(Map.of("soup", "image.png"), model.getRecipeImages());

        Files.writeString(file, "{\"recipes\":[{\"id\":\"soup\",\"name\":\" \"}]}");
        assertThrows(IOException.class, controller::loadRecipeChoices);
        assertEquals("Soup", model.getRecipeNames().get("soup"));
        assertEquals("image.png", model.getRecipeImages().get("soup"));
    }
}
