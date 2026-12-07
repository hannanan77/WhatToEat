package use_case.recipe_library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Online recipes that matched a name search.
 */
public class SearchOnlineRecipesOutputData {

    private final String query;
    private final List<OnlineRecipeMatch> matches;

    /**
     * Copies the matches so later changes to the source are ignored.
     *
     * @param query search text that was used
     * @param matches matching recipes in display order
     */
    public SearchOnlineRecipesOutputData(String query, List<OnlineRecipeMatch> matches) {
        this.query = query;
        this.matches = Collections.unmodifiableList(new ArrayList<>(matches));
    }

    public String getQuery() {
        return query;
    }

    public List<OnlineRecipeMatch> getMatches() {
        return matches;
    }
}
