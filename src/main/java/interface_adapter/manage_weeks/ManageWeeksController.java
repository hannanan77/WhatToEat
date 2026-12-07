package interface_adapter.manage_weeks;

import java.time.LocalDate;
import use_case.manage_weeks.ManageWeeksInputBoundary;

/** Translates sidebar actions into week-management requests. */
public final class ManageWeeksController {
    private final ManageWeeksInputBoundary input;

    /** Creates a controller for the week-management use case. */
    public ManageWeeksController(ManageWeeksInputBoundary input) {
        this.input = input;
    }

    /** Loads the available weeks. */
    public void load() {
        input.load();
    }

    /** Selects the given week. */
    public void select(LocalDate week) {
        input.select(week);
    }

    /** Adds a week or restores it to the visible list. */
    public void addOrRestore(LocalDate week) {
        input.addOrRestore(week);
    }

    /** Hides the given week from the sidebar. */
    public void hide(LocalDate week) {
        input.hide(week);
    }

    /** Moves a plan to a different week. */
    public void move(LocalDate source, LocalDate destination) {
        input.move(source, destination);
    }

    /** Deletes the given week and its saved plan. */
    public void delete(LocalDate week) {
        input.delete(week);
    }
}
