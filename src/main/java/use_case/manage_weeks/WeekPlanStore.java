package use_case.manage_weeks;

import entity.MealPlan;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/** Stores the weekly plans operated on by the sidebar. */
public interface WeekPlanStore {
    /** Lists the weeks with saved plans. */
    List<LocalDate> savedWeeks() throws IOException;

    /** Loads the plan for the given week. */
    MealPlan load(LocalDate week) throws IOException;

    /** Checks that the destination can receive the moved plan. */
    void checkMoveDestination(LocalDate destination) throws IOException;

    /** Stores the shifted plan and removes the source plan. */
    void moveWeek(LocalDate source, MealPlan destination) throws IOException;

    /** Preserves the existing order of the destination check and source load. */
    default void moveWeek(LocalDate source, LocalDate destination) throws IOException {
        if (!source.equals(destination)) {
            checkMoveDestination(destination);
            moveWeek(source, load(source).movedTo(destination));
        }
    }

    /** Deletes the stored plan for the given week. */
    void delete(LocalDate week) throws IOException;
}
