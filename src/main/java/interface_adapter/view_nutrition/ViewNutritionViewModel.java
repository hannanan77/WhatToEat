package interface_adapter.view_nutrition;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import use_case.view_nutrition.ViewNutritionOutputData;

/**
 * Stores display-ready nutrition values for the Swing view.
 */
public class ViewNutritionViewModel {

    public static final String VIEW_NAME = "view nutrition";

    /** Feedback for a partial result that can be retried. */
    public static final String RETRY_LOOKUP_MESSAGE =
            "Some ingredient details could not be loaded. "
                    + "Select Retry to try again.";

    private final PropertyChangeSupport propertyChangeSupport =
            new PropertyChangeSupport(this);

    private String recipeName = "No recipe selected";
    private String servings = "Servings unavailable";
    private String[] totalValues = unavailableValues();
    private String[] perServingValues = unavailableValues();
    private List<String[]> ingredientRows = new ArrayList<>();
    private String statusMessage = "Select a recipe to view its nutrition.";
    private boolean totalComplete;
    private boolean dataAvailable;
    private boolean containsEstimates;
    private boolean loading;
    private boolean error;
    /** Feedback for a partial result that can be retried, or null. */
    private String retryLookupMessage;
    private long activeRequestId;

    /**
     * Registers a listener for changes to the nutrition display state.
     *
     * @param listener listener to notify
     */
    public void addPropertyChangeListener(PropertyChangeListener listener) {
        propertyChangeSupport.addPropertyChangeListener(listener);
    }

    public synchronized String getRecipeName() {
        return recipeName;
    }

    public synchronized String getServings() {
        return servings;
    }

    public synchronized String[] getTotalValues() {
        return totalValues.clone();
    }

    public synchronized String[] getPerServingValues() {
        return perServingValues.clone();
    }

    public synchronized List<String[]> getIngredientRows() {
        return Collections.unmodifiableList(copyRows(ingredientRows));
    }

    public synchronized String getStatusMessage() {
        return statusMessage;
    }

    public synchronized boolean isTotalComplete() {
        return totalComplete;
    }

    public synchronized boolean isDataAvailable() {
        return dataAvailable;
    }

    /**
     * Reports whether any values in the current result are estimated.
     *
     * @return true when the current result contains an estimate
     */
    public synchronized boolean containsEstimates() {
        return containsEstimates;
    }

    public synchronized boolean isLoading() {
        return loading;
    }

    public synchronized boolean isError() {
        return error;
    }

    /**
     * Indicates whether a displayed partial result can be retried.
     *
     * @return true when an ingredient lookup or portion request failed
     */
    public synchronized boolean hasRetryableLookup() {
        return retryLookupMessage != null;
    }

    /**
     * Publishes display values if the result belongs to the active request.
     *
     * @param result completed nutrition request
     * @param formattedServings displayed serving count
     * @param formattedTotals displayed recipe totals
     * @param formattedPerServing displayed per-serving totals
     * @param formattedRows displayed ingredient rows
     * @param message summary for the displayed result
     * @param retryMessage feedback for a retryable lookup, or null
     */
    synchronized void setNutrition(
            final ViewNutritionOutputData result,
            final String formattedServings, final String[] formattedTotals,
            final String[] formattedPerServing,
            final List<String[]> formattedRows, final String message,
            final String retryMessage) {
        if (result.getRequestId() != activeRequestId) {
            return;
        }
        this.recipeName = result.getRecipeName();
        this.servings = formattedServings;
        this.totalValues = formattedTotals.clone();
        this.perServingValues = formattedPerServing.clone();
        this.ingredientRows = copyRows(formattedRows);
        this.statusMessage = message;
        this.totalComplete = result.isTotalComplete();
        this.dataAvailable = result.getTotalNutrition().hasAnyValue();
        this.containsEstimates = result.containsEstimates();
        this.retryLookupMessage = retryMessage;
        this.loading = false;
        this.error = false;
        notifyStateChanged();
    }

    synchronized void setLoading(long requestId, String recipeName, Integer servings) {
        activeRequestId = requestId;
        this.recipeName = recipeName;
        this.servings = servings == null
                ? "Servings unavailable"
                : "Servings: " + servings;
        clearNutritionData();
        totalValues = loadingValues();
        perServingValues = loadingValues();
        statusMessage = "Retrieving nutrition information from USDA.";
        loading = true;
        error = false;
        notifyStateChanged();
    }

    synchronized void setError(long requestId, String errorMessage) {
        if (requestId != activeRequestId) {
            return;
        }
        clearNutritionData();
        statusMessage = errorMessage;
        loading = false;
        error = true;
        notifyStateChanged();
    }

    /**
     * Identifies results that can be reused when the dialog reopens.
     *
     * @return whether the result has settled without a retryable failure
     */
    synchronized boolean canKeepCompletedResult() {
        return !loading && !error && retryLookupMessage == null;
    }

    /**
     * Blocks background updates from invalidated requests.
     *
     * @param requestId ID that subsequent updates must match
     */
    synchronized void invalidateRequest(final long requestId) {
        activeRequestId = requestId;
    }

    private void clearNutritionData() {
        totalValues = unavailableValues();
        perServingValues = unavailableValues();
        ingredientRows = new ArrayList<>();
        totalComplete = false;
        dataAvailable = false;
        containsEstimates = false;
        retryLookupMessage = null;
    }

    private static List<String[]> copyRows(final List<String[]> rows) {
        final List<String[]> copy = new ArrayList<>();
        for (String[] row : rows) {
            copy.add(row.clone());
        }
        return copy;
    }

    synchronized void notifyStateChanged() {
        propertyChangeSupport.firePropertyChange("state", null, this);
    }

    private static String[] unavailableValues() {
        return new String[] {
            "Not Available", "Not Available", "Not Available", "Not Available"
        };
    }

    private static String[] loadingValues() {
        return new String[] {
            "Calculating...", "Calculating...", "Calculating...", "Calculating..."
        };
    }

    /**
     * Captures all display fields under the same monitor as updates.
     *
     * @return one stable state for an entire render on the event thread
     */
    public synchronized DisplayState snapshot() {
        return new DisplayState(this);
    }

    /** Immutable display values from one point in time. */
    public static final class DisplayState {
        /** The displayed recipe name. */
        private final String recipeName;
        /** The displayed serving count. */
        private final String servings;
        /** A copy of the recipe totals. */
        private final String[] totalValues;
        /** A copy of the per-serving totals. */
        private final String[] perServingValues;
        /** Copies of the ingredient rows. */
        private final List<String[]> ingredientRows;
        /** The status message. */
        private final String statusMessage;
        /** Whether the recipe totals are complete. */
        private final boolean totalComplete;
        /** Whether any nutritional data is available. */
        private final boolean dataAvailable;
        /** Whether the result contains estimates. */
        private final boolean containsEstimates;
        /** Whether the request is loading. */
        private final boolean loading;
        /** Whether the request failed. */
        private final boolean error;
        /** Feedback for a retryable lookup, or null. */
        private final String retryLookupMessage;

        private DisplayState(final ViewNutritionViewModel model) {
            // The model replaces arrays and rows on update. Getters copy them.
            recipeName = model.recipeName;
            servings = model.servings;
            totalValues = model.totalValues;
            perServingValues = model.perServingValues;
            ingredientRows = model.ingredientRows;
            statusMessage = model.statusMessage;
            totalComplete = model.totalComplete;
            dataAvailable = model.dataAvailable;
            containsEstimates = model.containsEstimates;
            loading = model.loading;
            error = model.error;
            retryLookupMessage = model.retryLookupMessage;
        }

        /**
         * Gets the recipe name captured for this render.
         *
         * @return the displayed recipe name
         */
        public String getRecipeName() {
            return recipeName;
        }

        /**
         * Gets the formatted serving count.
         *
         * @return the displayed serving count
         */
        public String getServings() {
            return servings;
        }

        /**
         * Gets the formatted values for the whole recipe.
         *
         * @return a copy of the recipe totals
         */
        public String[] getTotalValues() {
            return totalValues.clone();
        }

        /**
         * Gets the formatted values for one serving.
         *
         * @return a copy of the per-serving totals
         */
        public String[] getPerServingValues() {
            return perServingValues.clone();
        }

        /**
         * Gets the formatted rows of the ingredient table.
         *
         * @return copies of the ingredient rows
         */
        public List<String[]> getIngredientRows() {
            return Collections.unmodifiableList(copyRows(ingredientRows));
        }

        /**
         * Gets the feedback associated with this display state.
         *
         * @return the status message
         */
        public String getStatusMessage() {
            return statusMessage;
        }

        /**
         * Checks whether all recipe totals are available.
         *
         * @return whether the recipe totals are complete
         */
        public boolean isTotalComplete() {
            return totalComplete;
        }

        /**
         * Checks whether the result includes any nutrition data.
         *
         * @return whether any nutritional data is available
         */
        public boolean isDataAvailable() {
            return dataAvailable;
        }

        /**
         * Checks whether the displayed result uses estimated values.
         *
         * @return whether the result contains estimates
         */
        public boolean containsEstimates() {
            return containsEstimates;
        }

        /**
         * Checks whether the nutrition request is still running.
         *
         * @return whether the request is loading
         */
        public boolean isLoading() {
            return loading;
        }

        /**
         * Checks whether the nutrition request failed.
         *
         * @return whether the request failed
         */
        public boolean isError() {
            return error;
        }

        /**
         * Checks whether the result includes a temporary lookup issue.
         *
         * @return whether a lookup can be retried
         */
        public boolean hasRetryableLookup() {
            return retryLookupMessage != null;
        }

        /**
         * Gets the message for a temporary lookup issue.
         *
         * @return safe feedback for a retryable lookup, or null
         */
        public String getRetryLookupMessage() {
            return retryLookupMessage;
        }
    }
}
