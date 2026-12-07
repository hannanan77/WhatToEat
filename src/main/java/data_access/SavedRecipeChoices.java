package data_access;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.weekly_meal_plan.RecipeChoice;
import use_case.weekly_meal_plan.RecipeChoiceReader;

/** Reads only the planner's fields so unrelated recipe details cannot break its picker. */
public final class SavedRecipeChoices implements RecipeChoiceReader {
    private final Path collectionFile;

    /** Reads planner choices from the specified recipe collection file. */
    public SavedRecipeChoices(Path collectionFile) {
        this.collectionFile = collectionFile;
    }

    @Override
    public List<RecipeChoice> load() throws IOException {
        String contents;
        try {
            contents = Files.readString(collectionFile);
        } catch (NoSuchFileException exception) {
            return List.of();
        }

        Map<String, RecipeChoice> choices = new LinkedHashMap<>();
        try {
            for (JSONObject recipe : FileRecipeLibraryDataAccess.parseRecipeObjects(contents)) {
                String id = recipe.getString("id");
                String name = recipe.getString("name");
                if (id.isBlank() || name.isBlank()) {
                    throw new IOException("A saved recipe is missing its ID or name.");
                }
                String image = recipe.optString("imageUrl", "");
                RecipeChoice first = choices.get(id);
                if (first == null) {
                    choices.put(id, new RecipeChoice(id, name, image));
                } else if (first.imageLocation.isBlank() && !image.isBlank()) {
                    choices.put(id, new RecipeChoice(id, first.name, image));
                }
            }
        } catch (JSONException exception) {
            throw new IOException("Saved recipes could not be read.", exception);
        }
        return List.copyOf(choices.values());
    }
}
