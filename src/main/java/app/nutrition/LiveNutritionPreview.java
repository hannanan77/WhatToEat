package app.nutrition;

import entity.Ingredient;
import entity.Recipe;
import java.awt.BorderLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/** Development-only launcher for verifying live USDA Nutrition data. */
public final class LiveNutritionPreview {

    private LiveNutritionPreview() {
    }

    /**
     * Opens the live USDA nutrition preview on the Swing event thread.
     *
     * @param args unused command-line arguments
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> createPreview().setVisible(true));
    }

    static JFrame createPreview() {
        final JFrame frame = new JFrame("WhatToEat - Live USDA Nutrition");
        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        final NutritionAssembly nutritionAssembly = new NutritionAssembly(frame);
        final JButton openButton = new JButton("Open Live Nutrition");
        final JLabel statusLabel = new JLabel(
                "Uses the USDA proxy. No personal API key is required.",
                SwingConstants.CENTER);

        openButton.addActionListener(event -> nutritionAssembly.showForRecipe(
                createLiveRecipe(), openButton));

        final JPanel content = new JPanel(new BorderLayout(0, 16));
        content.setBorder(BorderFactory.createEmptyBorder(36, 36, 36, 36));
        content.add(openButton, BorderLayout.CENTER);
        content.add(statusLabel, BorderLayout.SOUTH);
        frame.setContentPane(content);
        frame.setSize(560, 200);
        frame.setLocationRelativeTo(null);
        return frame;
    }

    private static Recipe createLiveRecipe() {
        final List<Ingredient> ingredients = List.of(
                new Ingredient("Chicken breast", 200.0, "g"),
                new Ingredient("Onion", 1.0, "piece"),
                new Ingredient("Olive oil", 1.0, "tbsp"),
                new Ingredient("Butter", 1.0, "tbsp")
        );
        return new Recipe(
                "live-usda-preview",
                "Live USDA Nutrition Recipe",
                ingredients,
                List.of("Use the returned nutrition data for development verification."),
                null,
                2
        );
    }
}
