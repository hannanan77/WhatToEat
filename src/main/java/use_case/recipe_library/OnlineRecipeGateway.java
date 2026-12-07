package use_case.recipe_library;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Reads recipes from an online catalogue. Implementations perform network I/O.
 */
public interface OnlineRecipeGateway {

    /**
     * Searches the catalogue by recipe name.
     *
     * @param name recipe name to search for
     * @return matching recipes, which may be empty
     * @throws IOException when the catalogue cannot be read
     */
    List<OnlineRecipe> searchByName(String name) throws IOException;

    /**
     * Loads one catalogue recipe by its meal id.
     *
     * @param mealId catalogue meal id
     * @return the recipe, or empty when it is no longer available
     * @throws IOException when the catalogue cannot be read
     */
    Optional<OnlineRecipe> findByMealId(String mealId) throws IOException;
}
