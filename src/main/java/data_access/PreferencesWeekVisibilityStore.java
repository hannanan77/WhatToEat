package data_access;

import use_case.manage_weeks.WeekVisibilityStore;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

public final class PreferencesWeekVisibilityStore implements WeekVisibilityStore {
    private final Preferences preferences;

    public PreferencesWeekVisibilityStore(Preferences preferences) {
        this.preferences = preferences;
    }

    @Override
    public String[] storedDates() throws IOException {
        try {
            return preferences.keys();
        } catch (BackingStoreException exception) {
            throw new IOException(exception);
        }
    }

    @Override
    public Visibility visibilityOf(LocalDate date) {
        switch (preferences.get(date.toString(), "visible")) {
            case "visible": return Visibility.VISIBLE;
            case "hidden": return Visibility.HIDDEN;
            case "removed": return Visibility.REMOVED;
            default: return Visibility.UNKNOWN;
        }
    }

    @Override
    public void store(LocalDate date, Visibility visibility) {
        preferences.put(date.toString(), visibility.name().toLowerCase(Locale.ROOT));
    }
}
