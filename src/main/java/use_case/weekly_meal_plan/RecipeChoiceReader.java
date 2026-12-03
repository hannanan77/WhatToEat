package use_case.weekly_meal_plan;

import java.io.IOException;
import java.util.List;

public interface RecipeChoiceReader {
    List<RecipeChoice> load() throws IOException;
}
