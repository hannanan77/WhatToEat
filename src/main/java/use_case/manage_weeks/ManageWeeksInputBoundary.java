package use_case.manage_weeks;

import java.time.LocalDate;

/** Defines the operations available on the planner sidebar. */
public interface ManageWeeksInputBoundary {
    /** Loads the available weeks and selects an initial week. */
    void load();

    /** Selects a week to display in the planner. */
    void select(LocalDate week);

    /** Adds a week or restores a hidden week. */
    void addOrRestore(LocalDate week);

    /** Hides the week from the default sidebar list. */
    void hide(LocalDate week);

    /** Moves the saved plan from the source week to the destination. */
    void move(LocalDate source, LocalDate destination);

    /** Deletes the saved plan for the week. */
    void delete(LocalDate week);
}
