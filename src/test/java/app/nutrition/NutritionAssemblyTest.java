package app.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import entity.Ingredient;
import entity.Recipe;
import interface_adapter.recipe_library.RecipeDisplayData;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.event.WindowListener;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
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
import view.nutrition.ViewNutritionDialog;
import view.recipe_library.RecipesPanel;

class NutritionAssemblyTest {

    private static final long TEST_TIMEOUT_SECONDS = 5;

    @Test
    void livePreviewAllowsOpeningNutritionWithoutUserApiKey() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JFrame frame = LiveNutritionPreview.createPreview();
            try {
                final Container content = frame.getContentPane();
                final BorderLayout layout = (BorderLayout) content.getLayout();
                final JButton open = (JButton) layout.getLayoutComponent(BorderLayout.CENTER);
                final JLabel status = (JLabel) layout.getLayoutComponent(BorderLayout.SOUTH);
                assertTrue(open.isEnabled());
                assertTrue(status.getText().contains("No personal API key is required"));
            } finally {
                frame.dispose();
            }
        });
    }

    @Test
    void defaultAssemblyCreatesOwnedDialogWithoutStartingLookup() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            final JFrame owner = new JFrame();
            try {
                final RecipesPanel panel = new RecipesPanel();
                final NutritionAssembly assembly = new NutritionAssembly(owner);
                owner.setContentPane(panel);
                assembly.connectTo(panel);
                assertEquals(1, owner.getOwnedWindows().length);
                assertTrue(owner.getOwnedWindows()[0] instanceof ViewNutritionDialog);
                owner.pack();
            } finally {
                owner.dispose();
            }
        });
    }

    @Test
    void selectionPrefetchIsReusedWhileOpenAndAfterClosing() throws Exception {
        try (PrefetchFixture fixture = new PrefetchFixture()) {
            fixture.select(recipe("a", "rice"));
            final Lookup prefetch = fixture.takeLookup("rice");
            fixture.select(recipe("a", "rice"));
            fixture.openNutrition();
            fixture.awaitBanner("Calculating nutrition");
            prefetch.succeed();
            fixture.awaitRows(1);
            assertIngredient(fixture, "rice");

            SwingUtilities.invokeAndWait(fixture.dialog::closeDialog);
            fixture.select(recipe("a", "rice"));
            fixture.openNutrition();
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(fixture.dialog.isVisible());
                assertEquals(1, fixture.table.getRowCount());
            });
            assertTrue(fixture.lookups.isEmpty());
        }
    }

    @Test
    void switchingClearingAndSameIdEditsKeepNutritionOnTheCurrentRecipe() throws Exception {
        try (PrefetchFixture fixture = new PrefetchFixture()) {
            fixture.select(recipe("a", "rice"));
            final Lookup first = fixture.takeLookup("rice");
            fixture.select(recipe("b", "beans"));
            final Lookup second = fixture.takeLookup("beans");
            SwingUtilities.invokeAndWait(() -> fixture.panel.setRecipes(List.of()));
            first.succeed();
            second.succeed();

            fixture.select(recipe("b", "beans"));
            fixture.takeLookup("beans").succeed();
            fixture.awaitRows(1);
            fixture.select(recipe("b", "lentils"));
            final Lookup revised = fixture.takeLookup("lentils");
            fixture.openNutrition();
            fixture.awaitBanner("Calculating nutrition");
            revised.succeed();
            fixture.awaitRows(1);
            assertIngredient(fixture, "lentils");
        }
    }

    @Test
    void failedPrefetchAndPartialResultsCanRetryThroughTheDialog() throws Exception {
        try (PrefetchFixture fixture = new PrefetchFixture()) {
            fixture.select(recipe("a", "rice", "beans"));
            fixture.takeTwoLookups().values().forEach(Lookup::fail);
            fixture.awaitBanner("Nutrition could not be loaded");

            fixture.openNutrition();
            final Map<String, Lookup> reopened = fixture.takeTwoLookups();
            reopened.get("rice").succeed();
            reopened.get("beans").fail();
            fixture.awaitBanner("Partial Nutrition Data");
            SwingUtilities.invokeAndWait(() -> {
                assertEquals(2, fixture.table.getRowCount());
                assertTrue(fixture.retry.isVisible());
            });
            SwingUtilities.invokeAndWait(() -> fixture.retry.doClick(0));
            fixture.takeTwoLookups().values().forEach(Lookup::succeed);
            fixture.awaitRows(2);
            SwingUtilities.invokeAndWait(() -> assertFalse(fixture.retry.isVisible()));
        }
    }

    @Test
    void partialPrefetchReusesItsRowsAndReopenCanRefreshTransientFailure() throws Exception {
        try (PrefetchFixture fixture = new PrefetchFixture()) {
            fixture.select(recipe("a", "rice", "beans"));
            final Map<String, Lookup> prefetch = fixture.takeTwoLookups();
            prefetch.get("rice").succeed();
            prefetch.get("beans").fail();
            fixture.awaitBanner("Partial Nutrition Data");

            fixture.openNutrition();
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(fixture.dialog.isVisible());
                assertEquals(2, fixture.table.getRowCount());
                assertTrue(fixture.retry.isVisible());
                fixture.dialog.dispatchEvent(
                        new WindowEvent(fixture.dialog, WindowEvent.WINDOW_CLOSING));
                assertFalse(fixture.dialog.isVisible());
            });
            fixture.openNutrition();
            fixture.takeTwoLookups().values().forEach(Lookup::succeed);
            fixture.awaitRows(2);
            SwingUtilities.invokeAndWait(() -> assertFalse(fixture.retry.isVisible()));
        }
    }

    @Test
    void failedRecipeResolutionInvalidatesPrefetchAndDisposalStopsTheExecutor() throws Exception {
        try (PrefetchFixture fixture = new PrefetchFixture()) {
            fixture.select(recipe("a", "rice"));
            final Lookup old = fixture.takeLookup("rice");
            SwingUtilities.invokeAndWait(() -> {
                fixture.panel.setRecipeResolver((id, externalId, success, failure) ->
                        failure.accept("Cannot resolve this recipe"));
                fixture.panel.showSavedRecipe("a");
            });
            old.succeed();
            fixture.select(recipe("a", "rice"));
            final Lookup pending = fixture.takeLookup("rice");
            SwingUtilities.invokeAndWait(fixture.owner::dispose);
            assertTrue(fixture.closed.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(fixture.executor.isShutdown());
            SwingUtilities.invokeAndWait(() -> fixture.panel.showSavedRecipe("a"));
            pending.succeed();
            assertTrue(fixture.executor.awaitTermination(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            SwingUtilities.invokeAndWait(() -> assertEquals(0, fixture.table.getRowCount()));
        }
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
        IngredientWeightLookup weightLookup = new IngredientWeightLookup() {};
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
            final Future<Boolean> first = executor.submit(
                    () -> observeLookupWorker(running, release));
            final Future<Boolean> second = executor.submit(
                    () -> observeLookupWorker(running, release));
            final Future<Boolean> third = executor.submit(
                    () -> observeLookupWorker(running, release));
            assertTrue(running.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals(Duration.ofSeconds(25), NutritionAssembly.LOOKUP_TIMEOUT);
            final Future<Boolean> fourth = executor.submit(
                    () -> observeLookupWorker(running, release));
            assertEquals(1, executor.getQueue().size());
            release.countDown();
            assertTrue(first.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(second.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(third.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(fourth.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } finally {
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
            final Future<Boolean> lookup = executor.submit(
                    () -> observeLookupWorker(running, release));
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
            assertThrows(RejectedExecutionException.class, () -> executor.execute(() -> {}));
            release.countDown();
            assertTrue(lookup.get(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertTrue(executor.awaitTermination(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } finally {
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
                } finally {
                    owner.dispose();
                }
            });
        } finally {
            executor.shutdownNow();
        }
    }

    private static Recipe recipe(String id, String... foods) {
        final List<Ingredient> ingredients = new ArrayList<>();
        for (String food : foods) {
            ingredients.add(new Ingredient(food, 100.0, "g"));
        }
        return new Recipe(id, "Recipe " + id, ingredients, List.of("Cook."), null, 2);
    }

    private static void assertIngredient(PrefetchFixture fixture, String food) throws Exception {
        SwingUtilities.invokeAndWait(() -> assertEquals(food, fixture.table.getValueAt(0, 0)));
    }

    private static Component component(Container container, String name) {
        for (Component child : container.getComponents()) {
            if (name.equals(child.getName())) {
                return child;
            }
            if (child instanceof Container) {
                final Component nested = component((Container) child, name);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static final class Lookup {
        private final String name;
        private final CompletableFuture<Optional<IngredientNutritionData>> result =
                new CompletableFuture<>();

        Lookup(String name) {
            this.name = name;
        }

        void succeed() {
            result.complete(Optional.of(
                    new IngredientNutritionData(200.0, 10.0, 20.0, 5.0, false, null)));
        }

        void fail() {
            result.completeExceptionally(new IllegalStateException("Offline lookup failure"));
        }
    }

    private static final class PrefetchFixture implements AutoCloseable {
        private final ExecutorService executor = NutritionAssembly.createLookupExecutor();
        private final BlockingQueue<Lookup> lookups = new LinkedBlockingQueue<>();
        private final CountDownLatch closed = new CountDownLatch(1);
        private final Map<String, RecipeDisplayData> cards = new HashMap<>();
        private JFrame owner;
        private RecipesPanel panel;
        private ViewNutritionDialog dialog;
        private JTable table;
        private JLabel status;
        private JButton retry;

        PrefetchFixture() throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                owner = new JFrame();
                panel = new RecipesPanel();
                owner.setContentPane(panel);
                final NutritionAssembly assembly = new NutritionAssembly(owner, this::findNutrition,
                        new IngredientWeightLookup() {}, executor);
                assembly.connectTo(panel);
                dialog = (ViewNutritionDialog) owner.getOwnedWindows()[0];
                table = (JTable) component(dialog, "nutrition-ingredient-table");
                status = (JLabel) component(dialog, "nutrition-status-title");
                retry = (JButton) component(dialog, "nutrition-retry-button");
                owner.addWindowListener(new WindowAdapter() {
                    @Override
                    public void windowClosed(WindowEvent event) {
                        closed.countDown();
                    }
                });
                owner.pack();
            });
        }

        void select(Recipe recipe) throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                panel.setRecipeResolver(
                        (id, externalId, success, failure) -> success.accept(recipe));
                cards.put(recipe.getId(), new RecipeDisplayData(recipe.getId(), recipe.getName(),
                        "Dinner", recipe.getServings(), null, List.of("Ingredients"),
                        recipe.getInstructions()));
                panel.setRecipes(List.copyOf(cards.values()));
                panel.showSavedRecipe(recipe.getId());
            });
        }

        void openNutrition() throws Exception {
            SwingUtilities.invokeAndWait(() -> {
                final JButton open = (JButton) component(panel, "recipe-view-nutrition");
                assertNotNull(open);
                assertTrue(open.isEnabled());
                SwingUtilities.invokeLater(() -> open.doClick(0));
            });
        }

        void awaitRows(int count) throws Exception {
            final CountDownLatch ready = new CountDownLatch(1);
            SwingUtilities.invokeAndWait(() -> {
                table.getModel().addTableModelListener(event -> {
                    assertTrue(SwingUtilities.isEventDispatchThread());
                    if (table.getRowCount() == count) {
                        ready.countDown();
                    }
                });
                if (table.getRowCount() == count) {
                    ready.countDown();
                }
            });
            assertTrue(ready.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS),
                    "Nutrition rows never appeared");
        }

        void awaitBanner(String title) throws Exception {
            final CountDownLatch ready = new CountDownLatch(1);
            SwingUtilities.invokeAndWait(() -> {
                status.addPropertyChangeListener("text", event -> {
                    assertTrue(SwingUtilities.isEventDispatchThread());
                    if (title.equals(event.getNewValue())) {
                        ready.countDown();
                    }
                });
                if (title.equals(status.getText())) {
                    ready.countDown();
                }
            });
            assertTrue(ready.await(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS),
                    "Expected banner: " + title);
        }

        Lookup takeLookup(String name) throws InterruptedException {
            final Lookup lookup = takeLookup();
            assertEquals(name, lookup.name);
            return lookup;
        }

        private Lookup takeLookup() throws InterruptedException {
            final Lookup lookup = lookups.poll(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            assertNotNull(lookup, "Expected a background ingredient lookup");
            return lookup;
        }

        Map<String, Lookup> takeTwoLookups() throws InterruptedException {
            final Map<String, Lookup> byName = new HashMap<>();
            for (int index = 0; index < 2; index++) {
                final Lookup lookup = takeLookup();
                byName.put(lookup.name, lookup);
            }
            assertEquals(2, byName.size());
            return byName;
        }

        private Optional<IngredientNutritionData> findNutrition(String name) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            final Lookup lookup = new Lookup(name);
            lookups.add(lookup);
            return lookup.result.orTimeout(TEST_TIMEOUT_SECONDS, TimeUnit.SECONDS).join();
        }

        @Override
        public void close() throws Exception {
            SwingUtilities.invokeAndWait(owner::dispose);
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
