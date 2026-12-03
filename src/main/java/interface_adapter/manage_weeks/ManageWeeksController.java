package interface_adapter.manage_weeks;

import use_case.manage_weeks.ManageWeeksInputBoundary;

import java.time.LocalDate;

public final class ManageWeeksController {
    private final ManageWeeksInputBoundary input;

    public ManageWeeksController(ManageWeeksInputBoundary input) {
        this.input = input;
    }

    public void load() {
        input.load();
    }

    public void select(LocalDate week) {
        input.select(week);
    }

    public void addOrRestore(LocalDate week) {
        input.addOrRestore(week);
    }

    public void hide(LocalDate week) {
        input.hide(week);
    }

    public void move(LocalDate source, LocalDate destination) {
        input.move(source, destination);
    }

    public void delete(LocalDate week) {
        input.delete(week);
    }
}
