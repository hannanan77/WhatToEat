package use_case.manage_weeks;

import java.io.IOException;
import java.time.LocalDate;

/** Persists the sidebar visibility of weekly plans. */
public interface WeekVisibilityStore {
    /** Describes how a week appears in the sidebar. */
    enum Visibility {
        VISIBLE, HIDDEN, REMOVED, UNKNOWN
    }

    /** Returns the dates for which visibility has been stored. */
    String[] storedDates() throws IOException;

    /** Returns the visibility recorded for the given date. */
    Visibility visibilityOf(LocalDate date);

    /** Records the visibility of the given date. */
    void store(LocalDate date, Visibility visibility);
}
