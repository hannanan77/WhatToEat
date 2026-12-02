package app;

import data_access.FileRecipeLibraryDataAccess;
import view.AddRecipeView;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Opens Add Recipe independently for manual development checks.
 * Uses the same default storage location as the main application.
 */
public final class AddRecipePreview {

    private AddRecipePreview() {
    }

    /**
     * Starts the standalone preview window.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            FileRecipeLibraryDataAccess recipeStore =
                new FileRecipeLibraryDataAccess(
                    FileRecipeLibraryDataAccess.defaultFile());

            AddRecipeView view = AddRecipeAssembly.createView(
                recipeStore,
                () -> {
                    // The standalone preview stays on this page after saving.
                });

            JFrame window = new JFrame("WhatToEat - Add Recipe");
            window.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
            window.setContentPane(view);
            window.setSize(900, 750);
            window.setLocationRelativeTo(null);
            window.setVisible(true);
        });
    }
}