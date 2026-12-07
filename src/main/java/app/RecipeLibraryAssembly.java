package app;

import interface_adapter.recipe_library.BrowseSavedRecipesController;
import interface_adapter.recipe_library.BrowseSavedRecipesPresenter;
import interface_adapter.recipe_library.DeleteRecipeController;
import interface_adapter.recipe_library.DeleteRecipePresenter;
import interface_adapter.recipe_library.ImportRecipeController;
import interface_adapter.recipe_library.ImportRecipePresenter;
import interface_adapter.recipe_library.RecipeBrowserViewModel;
import interface_adapter.recipe_library.ResolveSelectedRecipeController;
import interface_adapter.recipe_library.SearchOnlineRecipesController;
import interface_adapter.recipe_library.SearchOnlineRecipesPresenter;
import use_case.recipe_library.BrowseSavedRecipesInteractor;
import use_case.recipe_library.DeleteRecipeInteractor;
import use_case.recipe_library.ImportRecipeInteractor;
import use_case.recipe_library.OnlineRecipeGateway;
import use_case.recipe_library.RecipeImageCache;
import use_case.recipe_library.RecipeLibraryDataAccessInterface;
import use_case.recipe_library.ResolveSelectedRecipeInteractor;
import use_case.recipe_library.SearchOnlineRecipesInteractor;
import view.recipe_library.RecipesPanel;

/**
 * Wires the Recipe Library use cases: browse, search, import, resolve, and delete.
 */
public final class RecipeLibraryAssembly {

    private final RecipesPanel view;
    private final BrowseSavedRecipesController browseController;

    /**
     * Wires browse, search, import, resolve, and delete for one panel.
     *
     * @param library shared saved-recipe storage
     * @param images shared imported-image cache
     * @param gateway shared TheMealDB gateway
     */
    public RecipeLibraryAssembly(RecipeLibraryDataAccessInterface library,
                                 RecipeImageCache images,
                                 OnlineRecipeGateway gateway) {
        RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();

        browseController = new BrowseSavedRecipesController(
                new BrowseSavedRecipesInteractor(
                        library, new BrowseSavedRecipesPresenter(viewModel)),
                viewModel);
        SearchOnlineRecipesPresenter searchPresenter =
                new SearchOnlineRecipesPresenter(viewModel);
        SearchOnlineRecipesController searchController =
                new SearchOnlineRecipesController(
                        new SearchOnlineRecipesInteractor(
                                gateway, library, searchPresenter),
                        searchPresenter,
                        viewModel);
        final ImportRecipeController importController =
                new ImportRecipeController(
                        new ImportRecipeInteractor(
                                gateway,
                                library,
                                images,
                                new ImportRecipePresenter(
                                        viewModel, browseController::execute)),
                        viewModel);
        final ResolveSelectedRecipeController selectionController =
                new ResolveSelectedRecipeController(
                        new ResolveSelectedRecipeInteractor(library, gateway));

        view = new RecipesPanel();
        view.bind(viewModel);
        view.setOnlineSearchAction(
                () -> searchController.execute(view.getSearchText()));
        view.setShowCollectionAction(browseController::execute);
        DeleteRecipeController deleteController =
                new DeleteRecipeController(
                        new DeleteRecipeInteractor(
                                library,
                                new DeleteRecipePresenter(viewModel, browseController::execute)),
                        viewModel,
                        browseController::execute);
        view.setDeleteAction(deleteController::execute);
        view.setImportAction(importController::execute);
        view.setRecipeResolver(selectionController);
    }

    public RecipesPanel getView() {
        return view;
    }

    /**
     * Loads the saved collection into the panel.
     */
    public void loadCollection() {
        browseController.execute();
    }

    /**
     * Loads the saved collection, then runs the callback on the Swing thread.
     *
     * @param onLoaded callback run after the collection is published
     */
    public void loadCollection(Runnable onLoaded) {
        browseController.execute(onLoaded);
    }
}
