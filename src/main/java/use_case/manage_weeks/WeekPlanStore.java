package use_case.manage_weeks;

import entity.MealPlan;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

public interface WeekPlanStore {
    List<LocalDate> savedWeeks() throws IOException;
    MealPlan load(LocalDate week) throws IOException;
    void checkMoveDestination(LocalDate destination) throws IOException;
    void moveWeek(LocalDate source, MealPlan destination) throws IOException;
    void delete(LocalDate week) throws IOException;

    /** Preserves the existing order of the destination check and source load. */
    default void moveWeek(LocalDate source, LocalDate destination) throws IOException {
        if (!source.equals(destination)) {
            checkMoveDestination(destination);
            moveWeek(source, load(source).movedTo(destination));
        }
    }
}
