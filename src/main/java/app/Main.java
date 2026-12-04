package app;

import java.net.URL;

import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import app.nutrition.NutritionAssembly;
import data_access.FileRecipeLibraryDataAccess;
import data_access.recipe_library.LocalRecipeImageCache;
import data_access.recipe_library.TheMealDbGateway;
import use_case.recipe_library.OnlineRecipeGateway;
import use_case.recipe_library.RecipeImageCache;
import view.AppNavigation;
import view.recipe_library.RecipesPanel;

public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(Main::showApplication);
    }

    private static void showApplication() {
        final JFrame mainFrame = new JFrame("WhatToEat");
        mainFrame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        URL logoUrl = Main.class.getResource("/images/logo.jpg");
        if (logoUrl != null) {
            mainFrame.setIconImage(new ImageIcon(logoUrl).getImage());
        } else {
            System.err.println("Logo not found: /images/logo.jpg");
        }

        final FileRecipeLibraryDataAccess library =
                new FileRecipeLibraryDataAccess(FileRecipeLibraryDataAccess.defaultFile());
        final RecipeImageCache images =
                new LocalRecipeImageCache(LocalRecipeImageCache.defaultDirectory());
        final OnlineRecipeGateway gateway = new TheMealDbGateway();
        final RecipeLibraryAssembly recipeLibrary =
                new RecipeLibraryAssembly(library, images, gateway);
        final RecipesPanel recipesPanel = recipeLibrary.getView();

        final NutritionAssembly nutritionAssembly = new NutritionAssembly(mainFrame);
        nutritionAssembly.connectTo(recipesPanel);

        final boolean mac = System.getProperty("os.name").startsWith("Mac");
        if (mac) {
            mainFrame.getRootPane().putClientProperty("apple.awt.fullWindowContent", true);
            mainFrame.getRootPane().putClientProperty("apple.awt.transparentTitleBar", true);
            mainFrame.getRootPane().putClientProperty("apple.awt.windowTitleVisible", false);
        }

        final AppNavigation navigation = new AppNavigation(mac);
        final String recipesPage = "Recipes";
        navigation.addPage(recipesPage, () -> recipesPanel);
        navigation.addPage("Add Recipe", () -> AddRecipeAssembly.createView(library, () -> {
            recipeLibrary.loadCollection();
            navigation.showPage(recipesPage);
        }));
        navigation.addPage("Weekly Meal Plan", () ->
                WeeklyMealPlanAssembly.createPlanner(recipeId -> {
                    navigation.showPage(recipesPage);
                    recipeLibrary.loadCollection(() -> recipesPanel.showSavedRecipe(recipeId));
                }));
        navigation.showPage(recipesPage);
        mainFrame.setContentPane(navigation);
        mainFrame.setSize(1100, 720);
        mainFrame.setLocationRelativeTo(null);
        mainFrame.setVisible(true);
        recipeLibrary.loadCollection();
    }
}
