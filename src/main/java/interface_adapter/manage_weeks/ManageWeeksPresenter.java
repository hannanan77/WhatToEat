package interface_adapter.manage_weeks;

import interface_adapter.manage_weeks.ManageWeeksViewModel.FailureMessage;
import use_case.manage_weeks.ManageWeeksOutputBoundary;
import use_case.manage_weeks.ManageWeeksOutputData;

/** Converts week-management results into sidebar state and messages. */
public final class ManageWeeksPresenter implements ManageWeeksOutputBoundary {
    private final ManageWeeksViewModel model;

    /** Creates a presenter for the sidebar view model. */
    public ManageWeeksPresenter(ManageWeeksViewModel model) {
        this.model = model;
    }

    @Override
    public void showWeeks(ManageWeeksOutputData weeks) {
        model.showWeeks(weeks);
    }

    @Override
    public void showFailure(Failure failure) {
        switch (failure) {
            case LOAD:
                model.showFailure(new FailureMessage("Weekly Meal Planner",
                        "Some saved weeks could not be loaded.", false));
                break;
            case MOVE_CONFLICT:
                model.showFailure(new FailureMessage("Change Week Dates",
                        "That week already has a saved meal plan. Choose a different week.", true));
                break;
            case MOVE:
                model.showFailure(new FailureMessage("Change Week Dates",
                        "Could not move the saved meal plan.", false));
                break;
            case DELETE:
                model.showFailure(new FailureMessage("Delete Week",
                        "Could not delete the weekly meal plan.", false));
                break;
            default:
                break;
        }
    }
}
