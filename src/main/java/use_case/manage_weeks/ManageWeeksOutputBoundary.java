package use_case.manage_weeks;

public interface ManageWeeksOutputBoundary {
    enum Failure {
        LOAD, MOVE_CONFLICT, MOVE, DELETE
    }

    void showWeeks(ManageWeeksOutputData weeks);
    void showFailure(Failure failure);
}
