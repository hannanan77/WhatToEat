package app.nutrition;

import data_access.nutrition.UsdaNutritionDataAccess;
import entity.Recipe;
import interface_adapter.view_nutrition.ViewNutritionController;
import interface_adapter.view_nutrition.ViewNutritionPresenter;
import interface_adapter.view_nutrition.ViewNutritionViewModel;
import java.awt.Component;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JFrame;
import javax.swing.WindowConstants;
import use_case.recipe_library.OnlineRecipe;
import use_case.view_nutrition.IngredientWeightLookup;
import use_case.view_nutrition.IngredientWeightResolver;
import use_case.view_nutrition.NutritionDataAccessInterface;
import use_case.view_nutrition.ServingResolver;
import use_case.view_nutrition.ViewNutritionInputBoundary;
import use_case.view_nutrition.ViewNutritionInteractor;
import use_case.view_nutrition.ViewNutritionOutputBoundary;
import view.nutrition.SwingNutritionTaskRunner;
import view.nutrition.ViewNutritionDialog;
import view.nutrition.ViewNutritionView;
import view.recipe_library.RecipesPanel;

/** Constructs and retains the dependencies for the View Nutrition use case. */
public final class NutritionAssembly {

    /** Maximum wait for one recipe's ingredient lookup batch. */
    static final Duration LOOKUP_TIMEOUT = Duration.ofSeconds(25);
    /** Worker limit for the application window's ingredient lookups. */
    private static final int MAX_CONCURRENT_LOOKUPS = 3;

    private final ViewNutritionDialog dialog;
    /** Coordinates the recipe selected by the user and the Nutrition modal. */
    private final ViewNutritionController controller;
    /** Runs ingredient lookups for this window until disposal. */
    private final ExecutorService lookupExecutor;

    /**
     * Creates one reusable Nutrition dependency graph for the supplied owner.
     *
     * @param owner window that owns the dialog, or null for a standalone dialog
     */
    public NutritionAssembly(Window owner) {
        this(owner, new UsdaNutritionDataAccess());
    }

    private NutritionAssembly(final Window owner,
                              final UsdaNutritionDataAccess dataAccess) {
        this(owner, dataAccess, dataAccess, createLookupExecutor());
    }

    NutritionAssembly(final Window owner,
                      final NutritionDataAccessInterface nutritionDataAccess,
                      final IngredientWeightLookup weightLookup,
                      final ExecutorService executor) {
        this.lookupExecutor = executor;
        final ViewNutritionViewModel viewModel = new ViewNutritionViewModel();
        final ViewNutritionOutputBoundary presenter =
                new ViewNutritionPresenter(viewModel);
        final ViewNutritionInputBoundary interactor =
                new ViewNutritionInteractor(nutritionDataAccess, presenter,
                        lookupExecutor, LOOKUP_TIMEOUT,
                        createServingResolver(),
                        new IngredientWeightResolver(weightLookup));
        controller =
                new ViewNutritionController(interactor, viewModel,
                        new SwingNutritionTaskRunner());

        final ViewNutritionView view = new ViewNutritionView(viewModel);
        view.setViewNutritionController(controller);
        dialog = new ViewNutritionDialog(owner, view);
        shutDownLookupsOnClose(owner == null ? dialog : owner, lookupExecutor,
                controller::cancelCurrentRequest);
    }

    /**
     * Connects the recipe panel's selection and open actions to Nutrition.
     *
     * @param panel the recipe panel hosted by this assembly's owner
     */
    public void connectTo(final RecipesPanel panel) {
        panel.setRecipeSelectionAction(recipe -> {
            if (!lookupExecutor.isShutdown()) {
                controller.prefetch(recipe);
            }
        });
        panel.setRecipeSelectionClearedAction(() ->
                controller.selectionChanged(panel.getSelectedRecipeId()));
        panel.setRecipeSelectionFailedAction(
                message -> controller.prefetch(null));
        panel.setViewNutritionAction(this::showForRecipe);
    }

    static ServingResolver createServingResolver() {
        return new ServingResolver(OnlineRecipe::isImportedRecipeId);
    }

    static ExecutorService createLookupExecutor() {
        final AtomicInteger threadSequence = new AtomicInteger();
        return Executors.newFixedThreadPool(MAX_CONCURRENT_LOOKUPS, task -> {
            final Thread thread = new Thread(task,
                    "nutrition-lookup-" + threadSequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    static void shutDownLookupsOnClose(
            final Window owner, final ExecutorService executor,
            final Runnable cancelRequest) {
        owner.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(final WindowEvent event) {
                if (owner instanceof JFrame
                        && ((JFrame) owner).getDefaultCloseOperation()
                        == WindowConstants.EXIT_ON_CLOSE) {
                    stopLookups();
                }
            }

            @Override
            public void windowClosed(final WindowEvent event) {
                stopLookups();
            }

            private void stopLookups() {
                cancelRequest.run();
                executor.shutdown();
            }
        });
    }

    /**
     * Opens the reusable modal for the selected recipe.
     *
     * @param recipe recipe to display
     * @param opener component to refocus after closing, or null
     */
    public void showForRecipe(Recipe recipe, Component opener) {
        dialog.showForRecipe(recipe, opener);
    }
}
