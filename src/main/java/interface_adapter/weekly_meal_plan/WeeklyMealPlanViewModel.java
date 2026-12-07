package interface_adapter.weekly_meal_plan;

import entity.MealPlanEntry;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Stores display data and notifies the view when it changes. */
public class WeeklyMealPlanViewModel {
    private final PropertyChangeSupport support =
            new PropertyChangeSupport(this);

    private List<String> entries = new ArrayList<>();
    private List<MealPlanEntry> assignments = List.of();
    private Map<String, String> recipeNames = Map.of();
    private Map<String, String> recipeImages = Map.of();
    private boolean loadFailed;
    private String message = "";

    public List<String> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    void showRecipeChoices(Map<String, String> names, Map<String, String> images) {
        recipeNames = Map.copyOf(names);
        recipeImages = Map.copyOf(images);
    }

    public Map<String, String> getRecipeNames() {
        return recipeNames;
    }

    public Map<String, String> getRecipeImages() {
        return recipeImages;
    }

    /** Returns whether the selected week failed to load. */
    public boolean hasLoadFailed() {
        return loadFailed;
    }

    void showLoadFailure(String errorMessage) {
        loadFailed = true;
        showError(errorMessage);
    }

    public String getMessage() {
        return message;
    }

    public List<MealPlanEntry> getAssignments() {
        return assignments;
    }

    /** Publishes the successful result and refreshes the calendar state. */
    public void showSuccess(List<String> updatedEntries, List<MealPlanEntry> updatedAssignments,
                            String successMessage) {
        entries = new ArrayList<>(updatedEntries);
        assignments = List.copyOf(updatedAssignments);
        loadFailed = false;
        message = successMessage;
        support.firePropertyChange("state", null, null);
    }

    /** Publishes an error message to the view. */
    public void showError(String errorMessage) {
        message = errorMessage;
        support.firePropertyChange("state", null, null);
    }

    /** Registers a listener for calendar state changes. */
    public void addPropertyChangeListener(
            PropertyChangeListener listener) {
        support.addPropertyChangeListener(listener);
    }
}
