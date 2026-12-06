package use_case.view_nutrition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Calculation results for the View Recipe Nutrition use case.
 */
public class ViewNutritionOutputData {

    /** Availability shown for one ingredient row. */
    public enum DataStatus {
        AVAILABLE,
        ESTIMATED,
        NOT_AVAILABLE
    }

    /** Identifies where the serving count came from. */
    public enum ServingProvenance {
        GIVEN,
        ESTIMATED,
        DEFAULTED,
        UNKNOWN;

        public boolean isEstimated() {
            return this == ESTIMATED || this == DEFAULTED;
        }
    }

    /** Four nutrition values. Null fields remain explicitly unavailable. */
    public static class NutritionValues {
        private final Double caloriesKcal;
        private final Double proteinG;
        private final Double carbohydratesG;
        private final Double fatG;

        /**
         * Creates a set of nutrient values for a total or contribution.
         *
         * @param caloriesKcal energy in kilocalories, or null if unavailable
         * @param proteinG protein in grams, or null if unavailable
         * @param carbohydratesG carbohydrates in grams, or null if unavailable
         * @param fatG fat in grams, or null if unavailable
         */
        public NutritionValues(Double caloriesKcal, Double proteinG,
                               Double carbohydratesG, Double fatG) {
            this.caloriesKcal = caloriesKcal;
            this.proteinG = proteinG;
            this.carbohydratesG = carbohydratesG;
            this.fatG = fatG;
        }

        public Double getCaloriesKcal() {
            return caloriesKcal;
        }

        public Double getProteinG() {
            return proteinG;
        }

        public Double getCarbohydratesG() {
            return carbohydratesG;
        }

        public Double getFatG() {
            return fatG;
        }

        /**
         * Checks whether there is any nutrition value to display.
         *
         * @return true if at least one nutrient is available
         */
        public boolean hasAnyValue() {
            return caloriesKcal != null || proteinG != null
                    || carbohydratesG != null || fatG != null;
        }
    }

    /** Nutrition contribution and availability information for one ingredient. */
    public static class IngredientBreakdown {
        private final String ingredientName;
        private final Double quantity;
        private final String unit;
        private final NutritionValues contribution;
        private final DataStatus status;
        private final boolean estimatedWeight;
        private final boolean estimatedNutritionData;
        private final String note;
        /** A temporary lookup issue that can be retried. */
        private final String temporaryIssue;

        /**
         * Creates a result row for one ingredient.
         *
         * @param ingredientName display name of the ingredient
         * @param quantity amount specified by the recipe
         * @param unit unit for the recipe quantity
         * @param contribution nutrient amounts contributed by the ingredient
         * @param status availability status of the ingredient data
         * @param estimatedWeight whether the weight was estimated
         * @param estimatedNutritionData whether the nutrient values were estimated
         * @param note optional explanation for the displayed row
         */
        public IngredientBreakdown(String ingredientName, Double quantity, String unit,
                                   NutritionValues contribution, DataStatus status,
                                   boolean estimatedWeight, boolean estimatedNutritionData,
                                   String note) {
            this.ingredientName = ingredientName;
            this.quantity = quantity;
            this.unit = unit;
            this.contribution = contribution;
            this.status = status;
            this.estimatedWeight = estimatedWeight;
            this.estimatedNutritionData = estimatedNutritionData;
            this.note = note;
            this.temporaryIssue = null;
        }

        private IngredientBreakdown(
                final IngredientBreakdown source, final String issue) {
            this.ingredientName = source.ingredientName;
            this.quantity = source.quantity;
            this.unit = source.unit;
            this.contribution = source.contribution;
            this.status = source.status;
            this.estimatedWeight = source.estimatedWeight;
            this.estimatedNutritionData = source.estimatedNutritionData;
            this.note = source.note;
            this.temporaryIssue = issue;
        }

        final IngredientBreakdown withTemporaryIssue(final String issue) {
            return new IngredientBreakdown(this, issue);
        }

        /**
         * Returns a user-facing message for a failed or timed-out lookup.
         *
         * @return the retryable issue, or null if none occurred
         */
        public String getTemporaryIssue() {
            return temporaryIssue;
        }

        public String getIngredientName() {
            return ingredientName;
        }

        public Double getQuantity() {
            return quantity;
        }

        public String getUnit() {
            return unit;
        }

        public NutritionValues getContribution() {
            return contribution;
        }

        public DataStatus getStatus() {
            return status;
        }

        public boolean isEstimatedWeight() {
            return estimatedWeight;
        }

        public boolean isEstimatedNutritionData() {
            return estimatedNutritionData;
        }

        public String getNote() {
            return note;
        }
    }

    private final long requestId;
    private final String recipeId;
    private final String recipeName;
    private final Integer servings;
    private final ServingProvenance servingProvenance;
    private final NutritionValues totalNutrition;
    private final NutritionValues perServingNutrition;
    private final List<IngredientBreakdown> ingredientBreakdown;
    private final List<String> notes;
    private final boolean totalComplete;
    private final boolean perServingAvailable;
    private final boolean containsEstimates;

    /**
     * Creates a nutrition result with the default request identifier.
     *
     * @param recipeId identifier of the recipe
     * @param recipeName name displayed for the recipe
     * @param servings number of servings, or null if unknown
     * @param totalNutrition nutrition values for the whole recipe
     * @param perServingNutrition nutrition values for one serving
     * @param ingredientBreakdown nutrition results in ingredient order
     * @param notes messages explaining the results or their limitations
     * @param totalComplete whether all required contributions are available
     * @param perServingAvailable whether per-serving values can be displayed
     * @param containsEstimates whether any ingredient result uses an estimate
     */
    public ViewNutritionOutputData(String recipeId, String recipeName, Integer servings,
                                   NutritionValues totalNutrition,
                                   NutritionValues perServingNutrition,
                                   List<IngredientBreakdown> ingredientBreakdown,
                                   List<String> notes, boolean totalComplete,
                                   boolean perServingAvailable, boolean containsEstimates) {
        this(0L, recipeId, recipeName, servings, totalNutrition,
                perServingNutrition, ingredientBreakdown, notes, totalComplete,
                perServingAvailable, containsEstimates);
    }

    /**
     * Creates a nutrition result and treats a supplied serving count as given.
     *
     * @param requestId identifier of the nutrition request
     * @param recipeId identifier of the recipe
     * @param recipeName name displayed for the recipe
     * @param servings number of servings, or null if unknown
     * @param totalNutrition nutrition values for the whole recipe
     * @param perServingNutrition nutrition values for one serving
     * @param ingredientBreakdown nutrition results in ingredient order
     * @param notes messages explaining the results or their limitations
     * @param totalComplete whether all required contributions are available
     * @param perServingAvailable whether per-serving values can be displayed
     * @param containsEstimates whether any ingredient result uses an estimate
     */
    public ViewNutritionOutputData(long requestId,
                                   String recipeId, String recipeName, Integer servings,
                                   NutritionValues totalNutrition,
                                   NutritionValues perServingNutrition,
                                   List<IngredientBreakdown> ingredientBreakdown,
                                   List<String> notes, boolean totalComplete,
                                   boolean perServingAvailable, boolean containsEstimates) {
        this(requestId, recipeId, recipeName, servings,
                servings == null ? ServingProvenance.UNKNOWN : ServingProvenance.GIVEN,
                totalNutrition, perServingNutrition, ingredientBreakdown, notes,
                totalComplete, perServingAvailable, containsEstimates);
    }

    /**
     * Creates a nutrition result with explicit serving-count provenance.
     *
     * @param requestId identifier of the nutrition request
     * @param recipeId identifier of the recipe
     * @param recipeName name displayed for the recipe
     * @param servings number of servings, or null if unknown
     * @param servingProvenance source of the serving count, or reason it is unknown
     * @param totalNutrition nutrition values for the whole recipe
     * @param perServingNutrition nutrition values for one serving
     * @param ingredientBreakdown nutrition results in ingredient order
     * @param notes messages explaining the results or their limitations
     * @param totalComplete whether all required contributions are available
     * @param perServingAvailable whether per-serving values can be displayed
     * @param containsEstimates whether any ingredient result uses an estimate
     */
    public ViewNutritionOutputData(long requestId,
                                   String recipeId, String recipeName, Integer servings,
                                   ServingProvenance servingProvenance,
                                   NutritionValues totalNutrition,
                                   NutritionValues perServingNutrition,
                                   List<IngredientBreakdown> ingredientBreakdown,
                                   List<String> notes, boolean totalComplete,
                                   boolean perServingAvailable, boolean containsEstimates) {
        this.requestId = requestId;
        this.recipeId = recipeId;
        this.recipeName = recipeName;
        this.servings = servings;
        this.servingProvenance = servingProvenance;
        this.totalNutrition = totalNutrition;
        this.perServingNutrition = perServingNutrition;
        this.ingredientBreakdown = Collections.unmodifiableList(
                new ArrayList<>(ingredientBreakdown));
        this.notes = Collections.unmodifiableList(new ArrayList<>(notes));
        this.totalComplete = totalComplete;
        this.perServingAvailable = perServingAvailable;
        this.containsEstimates = containsEstimates;
    }

    public long getRequestId() {
        return requestId;
    }

    public String getRecipeId() {
        return recipeId;
    }

    public String getRecipeName() {
        return recipeName;
    }

    public Integer getServings() {
        return servings;
    }

    public ServingProvenance getServingProvenance() {
        return servingProvenance;
    }

    public NutritionValues getTotalNutrition() {
        return totalNutrition;
    }

    public NutritionValues getPerServingNutrition() {
        return perServingNutrition;
    }

    public List<IngredientBreakdown> getIngredientBreakdown() {
        return ingredientBreakdown;
    }

    public List<String> getNotes() {
        return notes;
    }

    public boolean isTotalComplete() {
        return totalComplete;
    }

    public boolean isPerServingAvailable() {
        return perServingAvailable;
    }

    /**
     * Reports whether the nutrition result relies on any estimates.
     *
     * @return true if an estimated value contributed to the result
     */
    public boolean containsEstimates() {
        return containsEstimates;
    }
}
