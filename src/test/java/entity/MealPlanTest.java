package entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MealPlanTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    private final MealPlan plan = new MealPlan(MONDAY);

    @Test
    void rejectsMissingWeekStart() {
        assertThrows(IllegalArgumentException.class, () -> new MealPlan(null));
    }

    @Test
    void rejectsMissingEntriesAndDatesOutsideTheWeek() {
        assertThrows(IllegalArgumentException.class, () -> plan.addEntry(null));
        assertThrows(IllegalArgumentException.class, () -> plan.getEntry(null, "Dinner"));
        assertThrows(IllegalArgumentException.class, () -> plan.getEntry(MONDAY.minusDays(1), "Dinner"));
        assertThrows(IllegalArgumentException.class, () -> plan.getEntry(MONDAY.plusDays(7), "Dinner"));
        assertTrue(plan.getEntries().isEmpty());
    }

    @Test
    void rejectsAddingToAnOccupiedSlotAndReplacingAnEmptySlot() {
        MealPlanEntry dinner = new MealPlanEntry(MONDAY, "Dinner", "soup");
        plan.addEntry(dinner);

        assertThrows(IllegalArgumentException.class,
                () -> plan.addEntry(new MealPlanEntry(MONDAY, "Dinner", "pasta")));
        assertThrows(IllegalArgumentException.class,
                () -> plan.replaceEntry(new MealPlanEntry(MONDAY, "Lunch", "salad")));
        assertEquals(List.of(dinner), plan.getEntries());
    }

    @Test
    void removesAnAssignmentOnlyWhenTheSlotIsOccupied() {
        plan.addEntry(new MealPlanEntry(MONDAY, "Dinner", "soup"));

        assertTrue(plan.removeEntry(MONDAY, "Dinner"));
        assertFalse(plan.removeEntry(MONDAY, "Dinner"));
        assertTrue(plan.getEntries().isEmpty());
    }
}
