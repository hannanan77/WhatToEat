package use_case.recipe_library;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Searches TheMealDB and reports whether each result is already imported.
 * It does not save anything.
 */
public class SearchOnlineRecipesInteractor implements SearchOnlineRecipesInputBoundary {

    private final OnlineRecipeGateway gateway;
    private final RecipeLibraryDataAccessInterface library;
    private final SearchOnlineRecipesOutputBoundary presenter;

    /**
     * Creates an interactor that searches the online catalogue.
     *
     * @param gateway online recipe catalogue
     * @param library saved recipe storage
     * @param presenter search presentation boundary
     */
    public SearchOnlineRecipesInteractor(OnlineRecipeGateway gateway,
                                         RecipeLibraryDataAccessInterface library,
                                         SearchOnlineRecipesOutputBoundary presenter) {
        this.gateway = gateway;
        this.library = library;
        this.presenter = presenter;
    }

    @Override
    public void execute(SearchOnlineRecipesInputData inputData) {
        String query = inputData == null ? null : inputData.getQuery();
        if (query == null || query.isBlank()) {
            presenter.prepareFailView("Enter a recipe name.");
            return;
        }

        String trimmed = query.trim();
        try {
            List<OnlineRecipe> recipes = gateway.searchByName(trimmed);
            List<OnlineRecipeMatch> matches = new ArrayList<>();
            for (OnlineRecipe recipe : recipes) {
                boolean imported = library.existsBySourceId(recipe.getMealId());
                matches.add(new OnlineRecipeMatch(recipe, imported));
            }
            presenter.prepareSuccessView(new SearchOnlineRecipesOutputData(trimmed, matches));
        } catch (IOException exception) {
            presenter.prepareFailView(failureMessage(exception));
        }
    }

    /**
     * Explains why a catalogue request failed.
     *
     * @param exception failure from the catalogue
     * @return message for the user
     */
    public static String failureMessage(IOException exception) {
        String message = exception.getMessage();
        if (message != null && message.contains("could not be read")) {
            return "TheMealDB returned data that could not be read.";
        }
        return "TheMealDB could not be reached. Check your connection and try again.";
    }
}
