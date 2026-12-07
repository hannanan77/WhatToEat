package interface_adapter.recipe_library;

import javax.swing.SwingWorker;
import use_case.recipe_library.SearchOnlineRecipesInputBoundary;
import use_case.recipe_library.SearchOnlineRecipesInputData;

/**
 * Starts an online recipe search off the Swing thread.
 */
public class SearchOnlineRecipesController {

    private final SearchOnlineRecipesInputBoundary interactor;
    private final SearchOnlineRecipesPresenter presenter;
    private final RecipeBrowserViewModel viewModel;

    /**
     * Creates a controller for searching TheMealDB.
     *
     * @param interactor search use case
     * @param presenter presenter that ignores stale results
     * @param viewModel state that shows the search is in progress
     */
    public SearchOnlineRecipesController(SearchOnlineRecipesInputBoundary interactor,
                                         SearchOnlineRecipesPresenter presenter,
                                         RecipeBrowserViewModel viewModel) {
        this.interactor = interactor;
        this.presenter = presenter;
        this.viewModel = viewModel;
    }

    /**
     * Searches TheMealDB for the entered recipe name.
     *
     * @param query recipe name to search for
     */
    public void execute(String query) {
        int request = presenter.startRequest();
        viewModel.setStatus("Searching TheMealDB...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                presenter.runRequest(request, () ->
                        interactor.execute(new SearchOnlineRecipesInputData(query)));
                return null;
            }
        }.execute();
    }
}
