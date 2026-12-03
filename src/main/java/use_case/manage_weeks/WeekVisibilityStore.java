package use_case.manage_weeks;

import java.io.IOException;
import java.time.LocalDate;

public interface WeekVisibilityStore {
    enum Visibility {
        VISIBLE, HIDDEN, REMOVED, UNKNOWN
    }

    String[] storedDates() throws IOException;
    Visibility visibilityOf(LocalDate date);
    void store(LocalDate date, Visibility visibility);
}
