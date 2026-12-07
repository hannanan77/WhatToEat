package interface_adapter.manage_weeks;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import use_case.manage_weeks.ManageWeeksOutputData;

/** Holds the sidebar state and publishes week-management results. */
public final class ManageWeeksViewModel {
    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private ManageWeeksOutputData weeks;

    public ManageWeeksOutputData getWeeks() {
        return weeks;
    }

    /** Registers a listener for sidebar updates and failures. */
    public void addPropertyChangeListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    void showWeeks(ManageWeeksOutputData next) {
        weeks = next;
        changes.firePropertyChange("weeks", null, next);
    }

    void showFailure(FailureMessage failure) {
        changes.firePropertyChange("failure", null, failure);
    }

    /** Contains the title, message, and severity for a week-management failure. */
    public static final class FailureMessage {
        public final String title;
        public final String message;
        public final boolean warning;

        FailureMessage(String title, String message, boolean warning) {
            this.title = title;
            this.message = message;
            this.warning = warning;
        }
    }
}
