package interface_adapter.add_recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import use_case.add_recipe.AddRecipeInputBoundary;
import use_case.add_recipe.AddRecipeInputData;

/**
 * Converts form values into input data and starts the use case.
 */
public class AddRecipeController {

    private final AddRecipeInputBoundary interactor;

    /**
     * Creates a controller for the Add Recipe use case.
     *
     * @param interactor the input boundary that runs the use case
     */
    public AddRecipeController(AddRecipeInputBoundary interactor) {
        this.interactor = Objects.requireNonNull(interactor);
    }

    /**
     * Converts the form values and starts the Add Recipe use case.
     *
     * @param name the recipe name
     * @param ingredientRows the ingredient rows entered in the form
     * @param instructionsText the instructions, one step per line
     * @param imageUrl the optional image URL
     * @param servings the number of servings
     */
    public void execute(
            String name,
            List<IngredientFormData> ingredientRows,
            String instructionsText,
            String imageUrl,
            Integer servings) {

        List<AddRecipeInputData.IngredientInputData> ingredients = null;

        if (ingredientRows != null) {
            ingredients = new ArrayList<>();

            for (IngredientFormData row : ingredientRows) {
                if (row == null) {
                    ingredients.add(null);
                } else {
                    ingredients.add(
                            new AddRecipeInputData.IngredientInputData(
                                    row.getName(),
                                    row.getQuantity(),
                                    row.getUnit()
                            )
                    );
                }
            }
        }

        List<String> instructions = new ArrayList<>();

        if (instructionsText != null) {
            for (String line : instructionsText.split("\\R")) {
                String step = line.trim();

                // Empty lines are treated as visual spacing.
                if (!step.isEmpty()) {
                    instructions.add(step);
                }
            }
        }

        String normalizedImageUrl = imageUrl;

        if (normalizedImageUrl != null) {
            normalizedImageUrl = normalizedImageUrl.trim();

            if (normalizedImageUrl.isEmpty()) {
                normalizedImageUrl = null;
            }
        }

        AddRecipeInputData inputData = new AddRecipeInputData(
                name,
                ingredients,
                instructions,
                normalizedImageUrl,
                servings
        );

        interactor.execute(inputData);
    }

    /**
     * Plain form values for one ingredient.
     * This is not an Ingredient entity.
     */
    public static class IngredientFormData {

        private final String name;
        private final Double quantity;
        private final String unit;

        /**
         * Creates the form values for one ingredient.
         *
         * @param name the ingredient name
         * @param quantity the ingredient quantity
         * @param unit the unit of measurement
         */
        public IngredientFormData(
                String name,
                Double quantity,
                String unit) {
            this.name = name;
            this.quantity = quantity;
            this.unit = unit;
        }

        public String getName() {
            return name;
        }

        public Double getQuantity() {
            return quantity;
        }

        public String getUnit() {
            return unit;
        }
    }
}