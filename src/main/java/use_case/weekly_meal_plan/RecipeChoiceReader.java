package use_case.weekly_meal_plan;

import java.io.IOException;
import java.util.List;

/** Reads the saved recipe information needed by the meal picker. */
public interface RecipeChoiceReader {
    /** Returns the available choices from the saved recipe collection. */
    List<RecipeChoice> load() throws IOException;
}
