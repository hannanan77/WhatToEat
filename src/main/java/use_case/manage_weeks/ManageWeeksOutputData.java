package use_case.manage_weeks;

import java.time.LocalDate;
import java.util.List;

/** A sidebar snapshot and any calendars invalidated by the operation. */
public final class ManageWeeksOutputData {
    public final List<LocalDate> visible;
    public final List<LocalDate> hidden;
    public final LocalDate selected;
    public final List<LocalDate> invalidated;

    /** Creates a sidebar snapshot and records which calendars need refreshing. */
    public ManageWeeksOutputData(List<LocalDate> visible, List<LocalDate> hidden,
                                 LocalDate selected, List<LocalDate> invalidated) {
        this.visible = List.copyOf(visible);
        this.hidden = List.copyOf(hidden);
        this.selected = selected;
        this.invalidated = List.copyOf(invalidated);
    }
}
