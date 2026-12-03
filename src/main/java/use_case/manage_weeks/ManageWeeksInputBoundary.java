package use_case.manage_weeks;

import java.time.LocalDate;

public interface ManageWeeksInputBoundary {
    void load();
    void select(LocalDate week);
    void addOrRestore(LocalDate week);
    void hide(LocalDate week);
    void move(LocalDate source, LocalDate destination);
    void delete(LocalDate week);
}
