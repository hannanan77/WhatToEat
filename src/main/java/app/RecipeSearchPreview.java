package app;

import data_access.FileRecipeLibraryDataAccess;
import data_access.recipe_library.LocalRecipeImageCache;
import data_access.recipe_library.TheMealDbGateway;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import use_case.recipe_library.OnlineRecipeGateway;
import use_case.recipe_library.RecipeImageCache;
import use_case.recipe_library.RecipeLibraryDataAccessInterface;

/**
 * Development window for searching TheMealDB and importing into the local library.
 * This is not the team's shared application frame.
 */
public class RecipeSearchPreview {

    /**
     * Opens the search and import preview.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(RecipeSearchPreview::show);
    }

    private static void show() {
        RecipeLibraryDataAccessInterface library =
                new FileRecipeLibraryDataAccess(FileRecipeLibraryDataAccess.defaultFile());
        RecipeImageCache images = new LocalRecipeImageCache(
                LocalRecipeImageCache.defaultDirectory());
        OnlineRecipeGateway gateway = new TheMealDbGateway();
        RecipeLibraryAssembly recipeLibrary =
                new RecipeLibraryAssembly(library, images, gateway);

        JFrame frame = new JFrame("WhatToEat - Search and Import");
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.setContentPane(recipeLibrary.getView());
        frame.setSize(1100, 720);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        recipeLibrary.loadCollection();
    }
}
