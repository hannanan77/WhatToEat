package interface_adapter.recipe_library;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Display state shared by online search, import, and the saved collection.
 */
public class RecipeBrowserViewModel {

    private final PropertyChangeSupport support = new PropertyChangeSupport(this);

    private List<RecipeDisplayData> recipes = new ArrayList<>();
    private String status = "Your collection is empty.";

    /**
     * Registers a listener for collection and status updates.
     *
     * @param listener listener notified on the thread that changes the state
     */
    public void addPropertyChangeListener(PropertyChangeListener listener) {
        support.addPropertyChangeListener(listener);
    }

    public List<RecipeDisplayData> getRecipes() {
        return Collections.unmodifiableList(new ArrayList<>(recipes));
    }

    public String getStatus() {
        return status;
    }

    /**
     * Replaces the status text and notifies listeners.
     *
     * @param status message shown with the current recipes
     */
    public void setStatus(String status) {
        this.status = status;
        support.firePropertyChange("status", null, this);
    }

    /**
     * Replaces the visible recipes and status, then notifies listeners.
     *
     * @param recipes recipes to display
     * @param status message shown with those recipes
     */
    public void setRecipes(List<RecipeDisplayData> recipes, String status) {
        this.recipes = new ArrayList<>(recipes);
        this.status = status;
        support.firePropertyChange("state", null, this);
    }
}
