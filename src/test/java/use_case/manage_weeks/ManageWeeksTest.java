package use_case.manage_weeks;

import data_access.FileWeeklyMealPlanDataAccess;
import data_access.PreferencesWeekVisibilityStore;
import entity.MealPlan;
import entity.MealPlanEntry;
import interface_adapter.manage_weeks.ManageWeeksController;
import interface_adapter.manage_weeks.ManageWeeksPresenter;
import interface_adapter.manage_weeks.ManageWeeksViewModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.prefs.Preferences;

import static org.junit.jupiter.api.Assertions.*;

class ManageWeeksTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);

    @TempDir
    Path directory;

    @Test
    void preservesDefaultSelectionAndRestoresHiddenAssignmentsAfterRestart() throws Exception {
        Preferences preferences = temporaryPreferences();
        try {
            FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory);
            MealPlan plan = new MealPlan(MONDAY);
            plan.addEntry(new MealPlanEntry(MONDAY.plusDays(2), "Dinner", "soup"));
            storage.save(plan);
            ManageWeeksViewModel model = new ManageWeeksViewModel();
            ManageWeeksController controller = controller(storage, preferences, model);
            controller.load();
            assertEquals(MONDAY, model.getWeeks().selected);
            assertEquals(List.of(MONDAY.minusWeeks(2), MONDAY.minusWeeks(1), MONDAY,
                    MONDAY.plusWeeks(1), MONDAY.plusWeeks(2)), model.getWeeks().visible);

            controller.hide(MONDAY);
            assertEquals(MONDAY.minusWeeks(1), model.getWeeks().selected);
            assertEquals(List.of(MONDAY), model.getWeeks().hidden);
            assertEquals("hidden", preferences.get(MONDAY.toString(), ""));

            ManageWeeksViewModel reopened = new ManageWeeksViewModel();
            ManageWeeksController reader = controller(storage, preferences, reopened);
            reader.load();
            assertEquals(List.of(MONDAY), reopened.getWeeks().hidden);
            reader.addOrRestore(MONDAY);
            assertEquals(MONDAY, reopened.getWeeks().selected);
            assertEquals("soup", storage.load(MONDAY).getEntries().get(0).getRecipeId());
        } finally {
            preferences.removeNode();
        }
    }

    @Test
    void movesIntoUnstoredDefaultWeekAndDeletesItsAssignments() throws Exception {
        Preferences preferences = temporaryPreferences();
        try {
            FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory);
            MealPlan plan = new MealPlan(MONDAY);
            plan.addEntry(new MealPlanEntry(MONDAY.plusDays(6), " Lunch ", "soup"));
            storage.save(plan);
            ManageWeeksViewModel model = new ManageWeeksViewModel();
            ManageWeeksController controller = controller(storage, preferences, model);
            controller.load();

            LocalDate target = MONDAY.plusWeeks(1);
            controller.move(MONDAY, target);
            assertEquals(target, model.getWeeks().selected);
            assertEquals(List.of(MONDAY, target), model.getWeeks().invalidated);
            assertEquals("soup", storage.load(target).getEntry(target.plusDays(6), "Lunch").getRecipeId());
            assertTrue(storage.load(MONDAY).getEntries().isEmpty());

            controller.delete(target);
            assertTrue(storage.load(target).getEntries().isEmpty());
            assertEquals("removed", preferences.get(target.toString(), ""));
            assertFalse(model.getWeeks().visible.contains(target));

            ManageWeeksViewModel reopened = new ManageWeeksViewModel();
            controller(storage, preferences, reopened).load();
            assertFalse(reopened.getWeeks().visible.contains(target));
        } finally {
            preferences.removeNode();
        }
    }

    @Test
    void presentsConflictWithoutChangingSelectionOrStoredPlans() throws Exception {
        Preferences preferences = temporaryPreferences();
        try {
            FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory);
            LocalDate destination = MONDAY.plusWeeks(1);
            storage.save(new MealPlan(MONDAY));
            storage.save(new MealPlan(destination));
            ManageWeeksViewModel model = new ManageWeeksViewModel();
            AtomicReference<ManageWeeksViewModel.FailureMessage> failure = new AtomicReference<>();
            model.addPropertyChangeListener(event -> {
                if ("failure".equals(event.getPropertyName())) {
                    failure.set((ManageWeeksViewModel.FailureMessage) event.getNewValue());
                }
            });
            ManageWeeksController controller = controller(storage, preferences, model);
            controller.load();

            controller.move(MONDAY, MONDAY);
            assertNull(failure.get());
            controller.move(MONDAY, destination);
            assertEquals("Change Week Dates", failure.get().title);
            assertTrue(failure.get().warning);
            assertEquals(MONDAY, model.getWeeks().selected);
            assertTrue(storage.savedWeeks().containsAll(List.of(MONDAY, destination)));
        } finally {
            preferences.removeNode();
        }
    }

    @Test
    void reportsStorageFailuresAndKeepsTheVisibleWeeks() throws Exception {
        Preferences preferences = temporaryPreferences();
        try {
            FileWeeklyMealPlanDataAccess storage = new FileWeeklyMealPlanDataAccess(directory) {
                @Override
                public List<LocalDate> savedWeeks() throws IOException {
                    throw new IOException("Could not list plans");
                }

                @Override
                public void moveWeek(LocalDate source, MealPlan moved) throws IOException {
                    throw new IOException("Could not move plan");
                }

                @Override
                public void delete(LocalDate week) throws IOException {
                    throw new IOException("Could not delete plan");
                }
            };
            ManageWeeksViewModel model = new ManageWeeksViewModel();
            List<String> errors = new ArrayList<>();
            model.addPropertyChangeListener(event -> {
                if ("failure".equals(event.getPropertyName())) {
                    errors.add(((ManageWeeksViewModel.FailureMessage) event.getNewValue()).message);
                }
            });
            ManageWeeksController controller = controller(storage, preferences, model);
            controller.load();
            ManageWeeksOutputData before = model.getWeeks();
            assertEquals(MONDAY, before.selected);

            controller.move(MONDAY, MONDAY.plusWeeks(3));
            controller.delete(MONDAY);

            assertEquals(List.of("Some saved weeks could not be loaded.",
                    "Could not move the saved meal plan.",
                    "Could not delete the weekly meal plan."), errors);
            assertSame(before, model.getWeeks());
            assertEquals("", preferences.get(MONDAY.toString(), ""));
        } finally {
            preferences.removeNode();
        }
    }

    private static ManageWeeksController controller(FileWeeklyMealPlanDataAccess plans,
                                                     Preferences preferences,
                                                     ManageWeeksViewModel model) {
        return new ManageWeeksController(new ManageWeeksInteractor(plans,
                new PreferencesWeekVisibilityStore(preferences), new ManageWeeksPresenter(model),
                () -> MONDAY.plusDays(3)));
    }

    private static Preferences temporaryPreferences() {
        return Preferences.userRoot().node("/whattoeat-test/" + UUID.randomUUID());
    }
}
