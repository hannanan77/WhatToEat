package use_case.weekly_meal_plan;

import data_access.FileWeeklyMealPlanDataAccess;
import entity.MealPlan;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanController;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanPresenter;
import interface_adapter.weekly_meal_plan.WeeklyMealPlanViewModel;
import entity.MealPlanEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WeeklyMealPlanPersistenceTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private static final String WEDNESDAY = "2026-11-25";

    @TempDir
    Path directory;

    @Test
    void autosavesReplacementAndClear() {
        WeeklyMealPlanViewModel draft = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(draft, directory);
        editor.addEntry(WEDNESDAY, "Dinner", "pasta");
        editor.addEntry(WEDNESDAY, "Dinner", "soup");
        assertEquals(List.of("2026-11-25 | Dinner | soup"), draft.getEntries());

        WeeklyMealPlanViewModel reopened = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController reader = controller(reopened, directory);
        reader.loadPlan();
        assertEquals("soup", reopened.getAssignments().get(0).getRecipeId());

        editor.clearPlan();
        assertTrue(draft.getAssignments().isEmpty());
        reader.loadPlan();
        assertTrue(reopened.getAssignments().isEmpty());
    }

    @Test
    void presentsMealsOnTheSameDayInMealOrder() {
        WeeklyMealPlanViewModel draft = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(draft, directory);

        editor.addEntry(WEDNESDAY, "Dinner", "soup");
        editor.addEntry(WEDNESDAY, "Lunch", "salad");
        editor.addEntry(WEDNESDAY, "Breakfast", "oats");

        assertEquals(List.of(
                WEDNESDAY + " | Breakfast | oats",
                WEDNESDAY + " | Lunch | salad",
                WEDNESDAY + " | Dinner | soup"), draft.getEntries());
    }

    @Test
    void movesMealsToTheSameWeekdayAndProtectsAnExistingDestination() throws Exception {
        FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory);
        MealPlan original = new MealPlan(MONDAY);
        original.addEntry(new MealPlanEntry(LocalDate.parse(WEDNESDAY), "Dinner", "soup"));
        storage.save(original);

        LocalDate occupied = MONDAY.plusWeeks(1);
        storage.save(new MealPlan(occupied));
        assertThrows(FileAlreadyExistsException.class, () -> storage.moveWeek(MONDAY, occupied));
        assertEquals(1, storage.load(MONDAY).getEntries().size());

        LocalDate target = MONDAY.plusWeeks(2);
        storage.moveWeek(MONDAY, target);
        assertTrue(storage.load(MONDAY).getEntries().isEmpty());
        assertEquals("soup", storage.load(target).getEntry(target.plusDays(2), "Dinner").getRecipeId());
    }

    @Test
    void failedWritesKeepLastSavedPlanAndAllowRetry() throws Exception {
        FileWeeklyMealPlanDataAccess files = new FileWeeklyMealPlanDataAccess(directory);
        FailingPlanStore storage = new FailingPlanStore(files);
        WeeklyMealPlanViewModel model = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(model, storage);
        editor.loadPlan();

        storage.failWrites = true;
        editor.addEntry(WEDNESDAY, "Dinner", "soup");
        assertEquals("Could not save the meal assignment. Try again.", model.getMessage());
        assertTrue(model.getAssignments().isEmpty());
        assertTrue(files.savedWeeks().isEmpty());

        storage.failWrites = false;
        editor.addEntry(WEDNESDAY, "Dinner", "soup");
        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());

        storage.failWrites = true;
        editor.addEntry(WEDNESDAY, "Dinner", "pasta");
        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());
        editor.clearPlan();
        assertEquals("Could not save the cleared week. Try again.", model.getMessage());
        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());
        assertEquals("soup", files.load(MONDAY).getEntries().get(0).getRecipeId());

        storage.failWrites = false;
        editor.addEntry(WEDNESDAY, "Dinner", "pasta");
        assertEquals("pasta", files.load(MONDAY).getEntries().get(0).getRecipeId());
        editor.clearPlan();
        assertTrue(model.getAssignments().isEmpty());
        assertTrue(files.load(MONDAY).getEntries().isEmpty());
    }

    @Test
    void protectsMalformedFileUntilSuccessfulReload() throws Exception {
        Path file = directory.resolve(MONDAY + ".properties");
        String malformed = "invalid-slot=some-recipe";
        Files.writeString(file, malformed);
        WeeklyMealPlanViewModel model = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(model, directory);

        editor.loadPlan();
        assertTrue(model.hasLoadFailed());
        editor.addEntry(WEDNESDAY, "Dinner", "pasta");
        editor.clearPlan();
        editor.savePlan();
        assertEquals(malformed, Files.readString(file));
        assertTrue(model.getAssignments().isEmpty());

        MealPlan recovered = new MealPlan(MONDAY);
        recovered.addEntry(new MealPlanEntry(LocalDate.parse(WEDNESDAY), "Dinner", "soup"));
        FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory);
        storage.save(recovered);
        editor.loadPlan();
        assertFalse(model.hasLoadFailed());
        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());
        editor.addEntry(WEDNESDAY, "Dinner", "pasta");
        assertEquals("pasta", storage.load(MONDAY).getEntries().get(0).getRecipeId());
    }

    @Test
    void failedReloadKeepsTheLastGoodCalendarAndBlocksWrites() throws Exception {
        FileWeeklyMealPlanDataAccess files = new FileWeeklyMealPlanDataAccess(directory);
        FailingPlanStore storage = new FailingPlanStore(files);
        WeeklyMealPlanViewModel model = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(model, storage);
        editor.loadPlan();
        editor.addEntry(WEDNESDAY, "Dinner", "soup");

        storage.failReads = true;
        editor.loadPlan();
        assertTrue(model.hasLoadFailed());
        editor.clearPlan();
        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());
        assertEquals("soup", files.load(MONDAY).getEntries().get(0).getRecipeId());

        storage.failReads = false;
        editor.loadPlan();
        assertFalse(model.hasLoadFailed());
        editor.clearPlan();
        assertTrue(files.load(MONDAY).getEntries().isEmpty());
    }

    @Test
    void keepsItsOwnSnapshotWhenStorageMutatesASavedPlan() {
        WeeklyMealPlanDataAccessInterface storage = new WeeklyMealPlanDataAccessInterface() {
            @Override
            public MealPlan load(LocalDate start) {
                return new MealPlan(start);
            }

            @Override
            public void save(MealPlan plan) {
                plan.removeEntry(LocalDate.parse(WEDNESDAY), "Dinner");
            }
        };
        WeeklyMealPlanViewModel model = new WeeklyMealPlanViewModel();
        WeeklyMealPlanController editor = controller(model, storage);
        editor.loadPlan();
        editor.addEntry(WEDNESDAY, "Dinner", "soup");

        assertEquals(List.of(WEDNESDAY + " | Dinner | soup"), model.getEntries());
    }

    private static final class FailingPlanStore implements WeeklyMealPlanDataAccessInterface {
        private final FileWeeklyMealPlanDataAccess files;
        private boolean failReads;
        private boolean failWrites;

        private FailingPlanStore(FileWeeklyMealPlanDataAccess files) {
            this.files = files;
        }

        @Override
        public MealPlan load(LocalDate start) throws IOException {
            if (failReads) {
                throw new IOException("Simulated read failure");
            }
            return files.load(start);
        }

        @Override
        public void save(MealPlan plan) throws IOException {
            if (failWrites) {
                throw new IOException("Simulated write failure");
            }
            files.save(plan);
        }
    }

    private WeeklyMealPlanController controller(WeeklyMealPlanViewModel viewModel, Path path) {
        return controller(viewModel, new FileWeeklyMealPlanDataAccess(path));
    }

    private WeeklyMealPlanController controller(WeeklyMealPlanViewModel viewModel,
                                                WeeklyMealPlanDataAccessInterface storage) {
        return new WeeklyMealPlanController(new WeeklyMealPlanInteractor(
                new MealPlan(MONDAY), new WeeklyMealPlanPresenter(viewModel), storage));
    }
}
