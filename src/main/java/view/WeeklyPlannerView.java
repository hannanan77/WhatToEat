package view;

import interface_adapter.manage_weeks.ManageWeeksController;
import interface_adapter.manage_weeks.ManageWeeksViewModel;
import interface_adapter.manage_weeks.ManageWeeksViewModel.FailureMessage;
import java.awt.BorderLayout;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import use_case.manage_weeks.ManageWeeksOutputData;

/** Hosts the sidebar and the calendar for the selected week. */
public final class WeeklyPlannerView extends JPanel {
    private final ManageWeeksController controller;
    private final ManageWeeksViewModel viewModel;
    private final Function<LocalDate, WeeklyMealPlanView> calendarFactory;
    private final Map<LocalDate, WeeklyMealPlanView> views = new HashMap<>();
    private boolean showHidden;

    /** Creates the sidebar and opens calendars for selected weeks. */
    public WeeklyPlannerView(ManageWeeksController controller, ManageWeeksViewModel viewModel,
                             Function<LocalDate, WeeklyMealPlanView> calendarFactory) {
        super(new BorderLayout());
        this.controller = controller;
        this.viewModel = viewModel;
        this.calendarFactory = calendarFactory;
        viewModel.addPropertyChangeListener(event -> {
            if ("weeks".equals(event.getPropertyName())) {
                ManageWeeksOutputData weeks = viewModel.getWeeks();
                weeks.invalidated.forEach(views::remove);
                render(weeks);
            } else if ("failure".equals(event.getPropertyName())) {
                FailureMessage failure = (FailureMessage) event.getNewValue();
                JOptionPane.showMessageDialog(this, failure.message, failure.title,
                        failure.warning ? JOptionPane.WARNING_MESSAGE : JOptionPane.ERROR_MESSAGE);
            }
        });
    }

    private void render(ManageWeeksOutputData weeks) {
        WeekSidebar sidebar = new WeekSidebar(weeks.visible, weeks.hidden, weeks.selected,
                showHidden, value -> {
                    showHidden = value;
                    controller.select(viewModel.getWeeks().selected);
                }, controller::select, controller::addOrRestore, controller::hide,
                this::confirmDelete, controller::move);

        removeAll();
        if (weeks.selected != null) {
            WeeklyMealPlanView view = views.computeIfAbsent(weeks.selected, calendarFactory);
            view.setWeekSidebar(sidebar);
            add(view, BorderLayout.CENTER);
        } else {
            JPanel empty = new JPanel(new BorderLayout(UiTheme.SECTION_GAP, UiTheme.SECTION_GAP));
            empty.setBackground(UiTheme.BACKGROUND);
            empty.setBorder(BorderFactory.createEmptyBorder(
                UiTheme.PAGE_PADDING, UiTheme.PAGE_PADDING,
                    UiTheme.PAGE_PADDING, UiTheme.PAGE_PADDING));
            JLabel title = new JLabel("Weekly Meal Planner");
            title.setFont(UiTheme.HEADING_FONT);
            empty.add(title, BorderLayout.NORTH);
            JPanel left = new JPanel(new BorderLayout());
            left.setOpaque(false);
            left.add(sidebar, BorderLayout.NORTH);
            empty.add(left, BorderLayout.WEST);
            empty.add(new JLabel("Add a week or restore a hidden week to see its meal plan."),
                    BorderLayout.CENTER);
            add(empty, BorderLayout.CENTER);
        }
        revalidate();
        repaint();
    }


    private void confirmDelete(LocalDate week) {
        int answer = JOptionPane.showConfirmDialog(this,
                "Delete the week starting " + week + " and its saved meal plan?",
                "Delete Week", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            controller.delete(week);
        }
    }
}
