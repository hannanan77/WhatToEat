package app;

import java.awt.Component;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JFrame;
import javax.swing.RootPaneContainer;
import javax.swing.WindowConstants;

import entity.Recipe;
import data_access.UsdaNutritionDataAccess;
import interface_adapter.view_nutrition.ViewNutritionController;
import interface_adapter.view_nutrition.ViewNutritionPresenter;
import interface_adapter.view_nutrition.ViewNutritionViewModel;
import use_case.recipe_library.OnlineRecipe;
import use_case.view_nutrition.IngredientWeightResolver;
import use_case.view_nutrition.ServingResolver;
import use_case.view_nutrition.ViewNutritionInputBoundary;
import use_case.view_nutrition.ViewNutritionInteractor;
import use_case.view_nutrition.ViewNutritionOutputBoundary;
import view.SwingNutritionTaskRunner;
import view.ViewNutritionDialog;
import view.ViewNutritionView;
import view.recipe_library.RecipesPanel;

/** Constructs and retains the dependencies for the View Nutrition use case. */
public final class NutritionAssembly {

    /** Maximum wait for one recipe's ingredient lookup batch. */
    static final Duration LOOKUP_TIMEOUT = Duration.ofSeconds(25);
    /** Worker limit for the application window's ingredient lookups. */
    private static final int MAX_CONCURRENT_LOOKUPS = 3;

    private final ViewNutritionDialog dialog;

    /** Creates one reusable Nutrition dependency graph for the supplied owner. */
    public NutritionAssembly(Window owner) {
        final UsdaNutritionDataAccess nutritionDataAccess =
                new UsdaNutritionDataAccess();
        final ViewNutritionViewModel viewModel = new ViewNutritionViewModel();
        final ViewNutritionOutputBoundary presenter =
                new ViewNutritionPresenter(viewModel);
        final ExecutorService lookupExecutor = createLookupExecutor();
        final ViewNutritionInputBoundary interactor =
                new ViewNutritionInteractor(nutritionDataAccess, presenter,
                        lookupExecutor, LOOKUP_TIMEOUT,
                        createServingResolver(),
                        new IngredientWeightResolver(nutritionDataAccess));
        final ViewNutritionController controller =
                new ViewNutritionController(interactor, viewModel,
                        new SwingNutritionTaskRunner());

        final ViewNutritionView view = new ViewNutritionView(viewModel);
        view.setViewNutritionController(controller);
        dialog = new ViewNutritionDialog(owner, view);
        shutDownLookupsOnClose(owner == null ? dialog : owner, lookupExecutor,
                controller::cancelCurrentRequest);
        if (owner instanceof RootPaneContainer) {
            ((RootPaneContainer) owner).getRootPane().addPropertyChangeListener(
                    RecipesPanel.NUTRITION_RECIPE_PROPERTY,
                    event -> controller.prefetch((Recipe) event.getNewValue()));
        }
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

    /** Opens the reusable modal for the selected recipe. */
    public void showForRecipe(Recipe recipe, Component opener) {
        dialog.showForRecipe(recipe, opener);
    }
}
