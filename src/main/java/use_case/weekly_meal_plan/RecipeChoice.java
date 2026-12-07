package use_case.weekly_meal_plan;

/** The fields the planner needs from a saved recipe. */
public final class RecipeChoice {
    public final String id;
    public final String name;
    public final String imageLocation;

    /** Creates a picker entry from a recipe ID, name, and image location. */
    public RecipeChoice(String id, String name, String imageLocation) {
        this.id = id;
        this.name = name;
        this.imageLocation = imageLocation;
    }
}
