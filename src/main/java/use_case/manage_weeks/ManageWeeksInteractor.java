package use_case.manage_weeks;

import static use_case.manage_weeks.WeekVisibilityStore.Visibility.HIDDEN;
import static use_case.manage_weeks.WeekVisibilityStore.Visibility.REMOVED;
import static use_case.manage_weeks.WeekVisibilityStore.Visibility.VISIBLE;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.function.Supplier;

/** Manages week selection, visibility, and stored weekly plans. */
public final class ManageWeeksInteractor implements ManageWeeksInputBoundary {
    private final WeekPlanStore plans;
    private final WeekVisibilityStore visibility;
    private final ManageWeeksOutputBoundary output;
    private final Supplier<LocalDate> today;
    private final NavigableSet<LocalDate> weeks = new TreeSet<>();
    private LocalDate selected;

    /** Creates a week manager with storage, presentation, and a date supplier. */
    public ManageWeeksInteractor(WeekPlanStore plans, WeekVisibilityStore visibility,
                                 ManageWeeksOutputBoundary output, Supplier<LocalDate> today) {
        this.plans = plans;
        this.visibility = visibility;
        this.output = output;
        this.today = today;
    }

    @Override
    public void load() {
        LocalDate current = today.get().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int offset = -2; offset <= 2; offset++) {
            weeks.add(current.plusWeeks(offset));
        }
        try {
            weeks.addAll(plans.savedWeeks());
            for (String date : visibility.storedDates()) {
                weeks.add(LocalDate.parse(date));
            }
        } catch (IOException exception) {
            output.showFailure(ManageWeeksOutputBoundary.Failure.LOAD);
        }
        select(visibility.visibilityOf(current) == VISIBLE ? current : null);
    }

    @Override
    public void select(LocalDate week) {
        present(week, List.of());
    }

    @Override
    public void addOrRestore(LocalDate week) {
        visibility.store(week, VISIBLE);
        weeks.add(week);
        select(week);
    }

    @Override
    public void hide(LocalDate week) {
        visibility.store(week, HIDDEN);
        select(week.equals(selected) ? null : selected);
    }

    @Override
    public void move(LocalDate source, LocalDate destination) {
        if (source.equals(destination)) {
            return;
        }
        try {
            plans.moveWeek(source, destination);
            visibility.store(source, REMOVED);
            visibility.store(destination, VISIBLE);
            weeks.add(destination);
            present(destination, List.of(source, destination));
        } catch (FileAlreadyExistsException exception) {
            output.showFailure(ManageWeeksOutputBoundary.Failure.MOVE_CONFLICT);
        } catch (IOException exception) {
            output.showFailure(ManageWeeksOutputBoundary.Failure.MOVE);
        }
    }

    @Override
    public void delete(LocalDate week) {
        try {
            plans.delete(week);
            visibility.store(week, REMOVED);
            present(week.equals(selected) ? null : selected, List.of(week));
        } catch (IOException exception) {
            output.showFailure(ManageWeeksOutputBoundary.Failure.DELETE);
        }
    }

    private void present(LocalDate requested, List<LocalDate> invalidated) {
        List<LocalDate> visible = new ArrayList<>();
        List<LocalDate> hidden = new ArrayList<>();
        for (LocalDate week : weeks) {
            switch (visibility.visibilityOf(week)) {
                case VISIBLE:
                    visible.add(week);
                    break;
                case HIDDEN:
                    hidden.add(week);
                    break;
                default:
                    break;
            }
        }
        if (requested == null && !visible.isEmpty()) {
            LocalDate anchor = selected == null ? today.get() : selected;
            selected = visible.stream().min(Comparator.comparingLong(
                    date -> Math.abs(date.toEpochDay() - anchor.toEpochDay()))).orElseThrow();
        } else {
            selected = requested;
        }
        output.showWeeks(new ManageWeeksOutputData(visible, hidden, selected, invalidated));
    }
}
