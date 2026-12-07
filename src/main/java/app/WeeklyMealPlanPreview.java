package app;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/** Opens the weekly calendar with the local recipe collection. */
public class WeeklyMealPlanPreview {

    /** Opens the standalone weekly planner window. */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JPanel view = WeeklyMealPlanAssembly.createPlanner(null);

            JFrame window = new JFrame("WhatToEat - Weekly Meal Plan");
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            window.setContentPane(view);
            window.setSize(1280, 800);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
    }
}
