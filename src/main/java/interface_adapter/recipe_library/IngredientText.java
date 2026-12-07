package interface_adapter.recipe_library;

import entity.Ingredient;
import java.util.ArrayList;
import java.util.List;

/**
 * Formats saved ingredients as the lines shown on a recipe card.
 */
public final class IngredientText {

    private IngredientText() {
    }

    /**
     * Formats each ingredient as one display line.
     *
     * @param ingredients ingredients in recipe order
     * @return one line per ingredient
     */
    public static List<String> lines(List<Ingredient> ingredients) {
        List<String> lines = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            if (ingredient.getQuantity() == null) {
                lines.add(unspecified(ingredient.getUnit())
                        ? ingredient.getName()
                        : ingredient.getName() + " (" + ingredient.getUnit() + ")");
            } else {
                lines.add(formatQuantity(ingredient.getQuantity())
                        + " " + ingredient.getUnit() + " " + ingredient.getName());
            }
        }
        return lines;
    }

    private static boolean unspecified(String unit) {
        return unit == null || unit.isBlank() || unit.equalsIgnoreCase("unspecified");
    }

    private static String formatQuantity(double quantity) {
        if (quantity == Math.rint(quantity)) {
            return Long.toString(Math.round(quantity));
        }
        return Double.toString(quantity);
    }
}
