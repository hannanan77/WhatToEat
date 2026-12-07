package use_case.manage_weeks;

/** Receives updated week selections and week-management errors. */
public interface ManageWeeksOutputBoundary {
    /** Identifies the operation or conflict that caused a failure. */
    enum Failure {
        LOAD, MOVE_CONFLICT, MOVE, DELETE
    }

    /** Presents the updated sidebar and its selected week. */
    void showWeeks(ManageWeeksOutputData weeks);

    /** Reports a week-management failure. */
    void showFailure(Failure failure);
}
