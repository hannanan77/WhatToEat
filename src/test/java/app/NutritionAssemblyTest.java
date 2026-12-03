package app;

import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import entity.Ingredient;
import entity.Recipe;
import org.junit.jupiter.api.Test;
import use_case.recipe_library.OnlineRecipe;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.IngredientWeightLookup;
import use_case.view_nutrition.IngredientWeightResolver;
import use_case.view_nutrition.NutritionDataAccessInterface;
import use_case.view_nutrition.ViewNutritionInputData;
import use_case.view_nutrition.ViewNutritionInteractor;
import use_case.view_nutrition.ViewNutritionOutputBoundary;
import use_case.view_nutrition.ViewNutritionOutputData;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;
import view.recipe_library.RecipesPanel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NutritionAssemblyTest {

    private static final long TEST_TIMEOUT_SECONDS = 5;

    @Test
    void assemblyRegistersPrefetchOnTheOwner() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JFrame owner = new JFrame();
            try {
                new NutritionAssembly(owner);
                String property = RecipesPanel.NUTRITION_RECIPE_PROPERTY;
                PropertyChangeListener[] listeners = owner.getRootPane()
                        .getPropertyChangeListeners(property);
                assertEquals(1, listeners.length);
                listeners[0].propertyChange(new PropertyChangeEvent(
                        owner.getRootPane(), property, null, null));
            }
            finally {
                for (Window child : owner.getOwnedWindows()) {
                    child.dispose();
                }
                owner.dispose();
            }
        });
    }

    @Test
    void servingResolverUsesTheRecipeLibraryImportConvention() {
        List<ViewNutritionOutputData> results = new ArrayList<>();
        ViewNutritionOutputBoundary output = new ViewNutritionOutputBoundary() {
            @Override
            public void prepareSuccessView(ViewNutritionOutputData result) {
                results.add(result);
            }

            @Override
            public void prepareFailView(long requestId, String errorMessage) {
                throw new AssertionError(errorMessage);
            }
        };
        NutritionDataAccessInterface dataAccess = name -> Optional.of(
                new IngredientNutritionData(200.0, 10.0, 20.0, 5.0, false, null));
        IngredientWeightLookup weightLookup = new IngredientWeightLookup() { };
        ViewNutritionInteractor interactor = new ViewNutritionInteractor(
                dataAccess, output, Runnable::run, NutritionAssembly.LOOKUP_TIMEOUT,
                NutritionAssembly.createServingResolver(),
                new IngredientWeightResolver(weightLookup));
        List<Ingredient> ingredients = List.of(new Ingredient("rice", 100.0, "g"));
        Recipe imported = new Recipe(OnlineRecipe.idForMeal("123"), "Rice",
                ingredients, List.of("Cook."), null, null);
        Recipe manual = new Recipe("manual-123", "Rice", ingredients,
                List.of("Cook."), null, null);

        interactor.execute(new ViewNutritionInputData(imported));
        interactor.execute(new ViewNutritionInputData(manual));

        assertEquals(2, results.size());
        assertEquals(4, results.get(0).getServings());
        assertEquals(ServingProvenance.DEFAULTED,
                results.get(0).getServingProvenance());
        assertEquals(50.0,
                results.get(0).getPerServingNutrition().getCaloriesKcal());
        assertNull(results.get(1).getServings());
        assertFalse(results.get(1).isPerServingAvailable());
        assertEquals(ServingProvenance.UNKNOWN,
                results.get(1).getServingProvenance());
    }

    @Test
    void lookupExecutorRunsAtMostThreeDaemonWorkers() throws Exception {
        ThreadPoolExecutor executor = (ThreadPoolExecutor) NutritionAssembly.createLookupExecutor();
        CountDownLatch running = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> observeLookupWorker(running, release));
            Future<Boolean> second = executor.submit(() -> observeLookupWorker(running, release));
            Future<Boolean> third = executor.submit(() -> observeLookupWorker(running, release));
            assertTrue(running.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals(Duration.ofSeconds(25), NutritionAssembly.LOOKUP_TIMEOUT);
            Future<Boolean> fourth = executor.submit(() -> observeLookupWorker(running, release));
            assertEquals(1, executor.getQueue().size());
            release.countDown();
            assertTrue(first.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(second.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(third.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(fourth.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        }
        finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void ownerDisposalStopsRequestsAndLetsRunningLookupsFinish() throws Exception {
        ExecutorService executor = NutritionAssembly.createLookupExecutor();
        CountDownLatch canceled = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        CountDownLatch running = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<Boolean> lookup = executor.submit(() -> observeLookupWorker(running, release));
            assertTrue(running.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> {
                JDialog owner = new JDialog();
                NutritionAssembly.shutDownLookupsOnClose(owner, executor, canceled::countDown);
                notifyWindowClosing(owner);
                assertFalse(executor.isShutdown());
                owner.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        closed.countDown();
                    }
                });
                owner.pack();
                owner.dispose();
            });
            assertTrue(closed.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals(0, canceled.getCount());
            assertTrue(executor.isShutdown());
            assertThrows(RejectedExecutionException.class, () -> executor.execute(() -> { }));
            release.countDown();
            assertTrue(lookup.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(executor.awaitTermination(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        }
        finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void exitOnCloseStopsLookupsButHidingKeepsThePoolReusable() throws Exception {
        ExecutorService executor = NutritionAssembly.createLookupExecutor();
        CountDownLatch canceled = new CountDownLatch(1);
        try {
            SwingUtilities.invokeAndWait(() -> {
                JFrame owner = new JFrame();
                try {
                    NutritionAssembly.shutDownLookupsOnClose(owner, executor, canceled::countDown);
                    owner.setDefaultCloseOperation(WindowConstants.HIDE_ON_CLOSE);
                    notifyWindowClosing(owner);
                    assertFalse(executor.isShutdown());
                    assertEquals(1, canceled.getCount());

                    owner.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
                    notifyWindowClosing(owner);
                    assertTrue(executor.isShutdown());
                    assertEquals(0, canceled.getCount());
                }
                finally {
                    owner.dispose();
                }
            });
        }
        finally {
            executor.shutdownNow();
        }
    }

    private static boolean observeLookupWorker(CountDownLatch running, CountDownLatch release)
            throws InterruptedException {
        running.countDown();
        assertTrue(release.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        Thread worker = Thread.currentThread();
        return worker.isDaemon() && worker.getName().startsWith("nutrition-lookup-");
    }

    private static void notifyWindowClosing(Window owner) {
        // Notify the registered listener without letting JFrame exit the test JVM.
        WindowEvent closing = new WindowEvent(owner, WindowEvent.WINDOW_CLOSING);
        for (WindowListener listener : owner.getWindowListeners()) {
            listener.windowClosing(closing);
        }
    }
}
