package interface_adapter.recipe_library;

import javax.swing.SwingWorker;
import use_case.recipe_library.ImportRecipeInputBoundary;
import use_case.recipe_library.ImportRecipeInputData;

/**
 * Starts import of one previewed online recipe off the Swing thread.
 */
public class ImportRecipeController {

    private final ImportRecipeInputBoundary interactor;
    private final RecipeBrowserViewModel viewModel;

    /**
     * Creates a controller for importing an online recipe.
     *
     * @param interactor import use case
     * @param viewModel state that shows the import is in progress
     */
    public ImportRecipeController(ImportRecipeInputBoundary interactor,
                                  RecipeBrowserViewModel viewModel) {
        this.interactor = interactor;
        this.viewModel = viewModel;
    }

    /**
     * Imports the catalogue recipe and shows that the save is in progress.
     *
     * @param mealId TheMealDB meal id
     */
    public void execute(String mealId) {
        viewModel.setStatus("Importing recipe...");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                interactor.execute(new ImportRecipeInputData(mealId));
                return null;
            }
        }.execute();
    }
}
