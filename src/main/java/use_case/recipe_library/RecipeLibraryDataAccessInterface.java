package use_case.recipe_library;

import entity.Recipe;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Shared local recipe library used by online import and by Build My Own.
 * Build My Own continues to call {@code AddRecipeDataAccessInterface.save}.
 * The file implementation of that interface is this same library.
 */
public interface RecipeLibraryDataAccessInterface {

    /**
     * Returns every saved recipe.
     *
     * @return saved recipes in stored order
     * @throws IOException when the library cannot be read
     */
    List<RecipeLibraryRecord> findAll() throws IOException;

    /**
     * Finds one saved recipe by its id.
     *
     * @param id saved recipe id
     * @return the record, or empty when it is missing
     * @throws IOException when the library cannot be read
     */
    Optional<RecipeLibraryRecord> findById(String id) throws IOException;

    /**
     * Reports whether a catalogue recipe is already saved.
     *
     * @param sourceId catalogue id of the online recipe
     * @return whether the library already contains that source
     * @throws IOException when the library cannot be read
     */
    boolean existsBySourceId(String sourceId) throws IOException;

    /**
     * Saves an imported recipe. The same source id cannot be stored twice.
     */
    void saveImported(Recipe recipe,
                      String sourceId,
                      String category,
                      String attribution) throws IOException, DuplicateRecipeException;

    /**
     * Removes a saved recipe. Missing ids are ignored.
     */
    void delete(String recipeId) throws IOException;
}
