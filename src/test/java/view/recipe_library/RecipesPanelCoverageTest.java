package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.imageio.ImageIO;

import java.awt.Component;
import java.awt.Container;
import java.awt.Image;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.Document;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import entity.Ingredient;
import entity.Recipe;
import interface_adapter.recipe_library.RecipeBrowserViewModel;
import interface_adapter.recipe_library.RecipeDisplayData;

class RecipesPanelCoverageTest {

    private final List<JFrame> frames = new ArrayList<>();

    @AfterEach
    void disposeFrames() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (JFrame frame : frames) {
                frame.dispose();
            }
            frames.clear();
        });
    }

    @Test
    void statusUpdatesDoNotRestoreRemovedCards() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            panel.bind(viewModel);
            viewModel.setRecipes(List.of(recipe("oats", "Morning oats", "Breakfast", 1, null,
                    List.of(), List.of())), "1 saved recipe.");
            panel.setRecipes(List.of());
            assertNull(find(panel, "recipe-card-oats"));

            viewModel.setStatus("Could not delete the recipe.");

            assertEquals("Could not delete the recipe.", label(panel, "recipes-status").getText());
            assertNull(find(panel, "recipe-card-oats"));

            viewModel.setRecipes(List.of(recipe("oats", "Morning oats", "Breakfast", 1, null,
                    List.of(), List.of())), "Could not delete the recipe.");
            assertEquals("Could not delete the recipe.", label(panel, "recipes-status").getText());
            assertNotNull(find(panel, "recipe-card-oats"));
        });
    }

    @Test
    void bindSearchButtonsAndEmptyContentCoverThePublicSurface() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            RecipeBrowserViewModel viewModel = new RecipeBrowserViewModel();
            panel.bind(viewModel);
            viewModel.setRecipes(List.of(recipe("oats", "Morning oats", "Breakfast", 1, null,
                    List.of(), List.of())), "16 saved recipes.");
            assertEquals("16 saved recipes.", label(panel, "recipes-status").getText());
            assertNotNull(find(panel, "recipe-card-oats"));

            click(find(panel, "recipe-card-oats"));
            assertTrue(text(panel, "recipe-detail-ingredients").contains("No ingredients provided."));
            assertTrue(text(panel, "recipe-detail-instructions").contains("No instructions provided."));

            AtomicInteger searches = new AtomicInteger();
            AtomicInteger collections = new AtomicInteger();
            panel.setOnlineSearchAction(searches::incrementAndGet);
            panel.setShowCollectionAction(collections::incrementAndGet);
            JTextField search = (JTextField) find(panel, "recipes-search");
            search.setText("oats");
            assertEquals("oats", panel.getSearchText());
            ((JButton) find(panel, "recipes-search-online")).doClick();
            ((JButton) find(panel, "recipes-show-collection")).doClick();
            assertEquals(1, searches.get());
            assertEquals(1, collections.get());
            assertEquals("", panel.getSearchText());

            panel.setOnlineSearchAction(null);
            panel.setShowCollectionAction(null);
            panel.setImportAction(null);
            panel.setRecipeSelectionAction(null);
            panel.setRecipeSelectionClearedAction(null);
            panel.setRecipeSelectionFailedAction(null);
            ((JButton) find(panel, "recipes-search-online")).doClick();
            ((JButton) find(panel, "recipes-show-collection")).doClick();
            panel.setRecipes(List.of(online("52771")));
            click(find(panel, "recipe-card-themealdb-52771"));
            ((JButton) find(panel, "recipe-import-button")).doClick();
            panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    onSuccess.accept(new Recipe("themealdb-52771", "Penne",
                            List.of(new Ingredient("pasta", 1.0, "lb")),
                            List.of("Boil."), null, 1)));
            click(find(panel, "recipe-card-themealdb-52771"));
            panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    onFailure.accept("  "));
            click(find(panel, "recipe-card-themealdb-52771"));

            for (DocumentListener listener
                    : ((javax.swing.text.AbstractDocument) search.getDocument())
                    .getDocumentListeners()) {
                listener.changedUpdate(changeEvent(search.getDocument()));
            }

            panel.setStatusMessage(" ");
            assertEquals(" ", label(panel, "recipes-status").getText());
            panel.setRecipes(Arrays.asList(null, recipe("bread", "Brown bread", "  ", 2, null,
                    List.of("Flour"), List.of("Bake"))));
            assertNotNull(find(panel, "recipe-card-bread"));
            assertNull(find(panel, "recipe-card-oats"));
        });
    }

    @Test
    void savedRecipeLookupDeleteAndDefaultActionsCoverRemainingBranches() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            ((JButton) find(panel, "recipes-search-online")).doClick();
            ((JButton) find(panel, "recipes-show-collection")).doClick();

            AtomicReference<String> deleted = new AtomicReference<>();
            RecipeCard.dismissDurationMillis = 0;
            panel.setDeleteAction(deleted::set);
            panel.setRecipes(List.of(
                    recipe("oats", "Morning oats", "Breakfast", 1, null,
                            List.of("Oats"), List.of("Cook")),
                    recipe("salad", "Herb salad", "Lunch", 2, null,
                            List.of("Herbs"), List.of("Toss"))));
            panel.showSavedRecipe("missing");
            assertEquals("This planned recipe is no longer in My Collection.",
                    label(panel, "recipes-status").getText());
            panel.showSavedRecipe("oats");
            assertEquals(EditorialTheme.CARD_SELECTED,
                    find(panel, "recipe-card-oats").getBackground());

            ((TrashIconButton) find(panel, "recipe-card-delete-salad")).click();
            assertEquals("salad", deleted.get());
            assertNotNull(find(panel, "recipe-card-oats"));

            ((TrashIconButton) find(panel, "recipe-card-delete-oats")).click();
            assertEquals("oats", deleted.get());
            assertNull(find(panel, "recipe-card-oats"));

            panel.setDeleteAction(null);
            panel.setRecipes(List.of(online("52771")));
            assertNull(find(panel, "recipe-card-delete-themealdb-52771"));
            click(find(panel, "recipe-card-themealdb-52771"));
            ((JButton) find(panel, "recipe-import-button")).doClick();

            panel.showEmptyCardFrames(2);
            click(find(panel, "recipe-card-frame-1"));
            paintTree(find(panel, "recipe-card-frame-1"));
            paintTree(find(panel, "recipes-detail-scroll"));

            try {
                Method selectRecipe = RecipesPanel.class.getDeclaredMethod(
                        "selectRecipe", String.class);
                selectRecipe.setAccessible(true);
                panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) -> { });
                panel.setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                        List.of("Oats"), List.of("Cook"))));
                selectRecipe.invoke(panel, "ghost");

                Method openNutrition = RecipesPanel.class.getDeclaredMethod(
                        "openViewNutrition", JButton.class);
                openNutrition.setAccessible(true);
                openNutrition.invoke(panel, new JButton("stale"));
            }
            catch (Exception exception) {
                throw new RuntimeException(exception);
            }
        });
        RecipeCard.dismissDurationMillis = 280;
    }

    @Test
    void emptyFramesClearALiveSelectionAndPaintThePlaceholderBars() throws Exception {
        CountDownLatch cleared = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            panel.setRecipeSelectionClearedAction(cleared::countDown);
            panel.setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                    List.of("Oats"), List.of("Cook"))));
            click(find(panel, "recipe-card-oats"));
            panel.showEmptyCardFrames(1);
            assertNotNull(find(panel, "recipe-card-frame-1"));
        });
        assertTrue(cleared.await(1, TimeUnit.SECONDS));
    }

    @Test
    void backgroundThreadsFlushStatusRecipesAndResolution() throws Exception {
        AtomicReference<RecipesPanel> panel = new AtomicReference<>();
        CountDownLatch published = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel created = layout(new RecipesPanel());
            created.setRecipeSelectionAction(recipe -> published.countDown());
            created.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    new Thread(() -> onSuccess.accept(entity(recipeId))).start());
            created.setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                    List.of("Oats"), List.of("Cook"))));
            click(find(created, "recipe-card-oats"));
            panel.set(created);
        });
        assertTrue(published.await(2, TimeUnit.SECONDS));

        panel.get().setStatusMessage("Saved.");
        panel.get().setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                List.of("Oats"), List.of("Cook"))));
        panel.get().showEmptyCardFrames(0);
        SwingUtilities.invokeAndWait(() -> { });
        SwingUtilities.invokeAndWait(() -> {
            panel.get().setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                    List.of("Oats"), List.of("Cook"))));
            panel.get().setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    new Thread(() -> onFailure.accept(null)).start());
            click(find(panel.get(), "recipe-card-oats"));
        });
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() ->
                assertEquals("Saved.", label(panel.get(), "recipes-status").getText()));
    }

    @Test
    void failedAndMismatchedResolutionsStayOnTheFailurePath() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            List<String> failures = new ArrayList<>();
            panel.setRecipeSelectionFailedAction(failures::add);
            panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    onSuccess.accept(null));
            panel.setRecipes(List.of(recipe("oats", "Morning oats", null, 1, null,
                    List.of("Oats"), List.of("Cook"))));
            click(find(panel, "recipe-card-oats"));
            assertEquals("The recipe could not be loaded.", failures.get(0));

            panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    onSuccess.accept(entity("other")));
            click(find(panel, "recipe-card-oats"));
            assertEquals("The recipe could not be loaded.", failures.get(1));
        });
    }

    @Test
    void aStaleNutritionButtonDoesNotOpenTheResolvedRecipe() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            List<Recipe> opened = new ArrayList<>();
            panel.setViewNutritionAction((recipe, button) -> opened.add(recipe));
            panel.setRecipeResolver((recipeId, mealId, onSuccess, onFailure) ->
                    onSuccess.accept(entity(recipeId)));
            panel.setRecipes(List.of(
                    recipe("oats", "Morning oats", null, 1, null,
                            List.of("Oats"), List.of("Cook")),
                    recipe("salad", "Herb salad", null, 1, null,
                            List.of("Herbs"), List.of("Toss"))));
            click(find(panel, "recipe-card-oats"));
            JButton stale = (JButton) find(panel, "recipe-view-nutrition");
            click(find(panel, "recipe-card-salad"));
            stale.doClick();
            assertTrue(opened.isEmpty());
            ((JButton) find(panel, "recipe-view-nutrition")).doClick();
            assertEquals(1, opened.size());
        });
    }

    @Test
    void remoteImageWorkerFinishesWhileTheRecipeIsStillSelected() throws Exception {
        com.sun.net.httpserver.HttpServer server =
                com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", bytes);
        byte[] png = bytes.toByteArray();
        server.createContext("/img.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, png.length);
            exchange.getResponseBody().write(png);
            exchange.close();
        });
        server.start();
        try {
            String imageUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/img.png";
            AtomicReference<RecipesPanel> panel = new AtomicReference<>();
            SwingUtilities.invokeAndWait(() -> {
                RecipesPanel created = layout(new RecipesPanel());
                created.setRecipes(List.of(recipe("photo", "Plated dish", null, 2,
                        imageUrl, List.of("Greens"), List.of("Plate"))));
                click(find(created, "recipe-card-photo"));
                panel.set(created);
            });
            long deadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < deadline) {
                AtomicReference<javax.swing.Icon> icon = new AtomicReference<>();
                SwingUtilities.invokeAndWait(() ->
                        icon.set(label(panel.get(), "recipe-detail-image-message").getIcon()));
                if (icon.get() != null) {
                    break;
                }
                Thread.sleep(50);
            }
            SwingUtilities.invokeAndWait(() ->
                    assertNotNull(label(panel.get(), "recipe-detail-image-message").getIcon()));
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void readWorkerImageSwallowsAFailedBackgroundLoad() throws Exception {
        Method readWorkerImage = RecipesPanel.class.getDeclaredMethod(
                "readWorkerImage", javax.swing.SwingWorker.class);
        readWorkerImage.setAccessible(true);
        javax.swing.SwingWorker<Image, Void> worker = new javax.swing.SwingWorker<Image, Void>() {
            @Override
            protected Image doInBackground() {
                throw new IllegalStateException("no image");
            }
        };
        worker.execute();
        Thread.sleep(80);
        assertNull(readWorkerImage.invoke(null, worker));
    }

    @Test
    void remoteAndBrokenImagesFallBackWithoutThrowing() throws Exception {
        AtomicReference<RecipesPanel> panel = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel created = layout(new RecipesPanel());
            created.setRecipes(List.of(recipe("photo", "Plated dish", null, 2,
                    "https://127.0.0.1:1/missing.png",
                    List.of("Greens"), List.of("Plate"))));
            click(find(created, "recipe-card-photo"));
            created.setRecipes(List.of(recipe("photo", "Plated dish", null, 2,
                    "http://127.0.0.1:1/also-missing.png",
                    List.of("Greens"), List.of("Plate"))));
            click(find(created, "recipe-card-photo"));
            created.setRecipes(List.of(recipe("photo", "Plated dish", null, 2,
                    "file:%zz",
                    List.of("Greens"), List.of("Plate"))));
            click(find(created, "recipe-card-photo"));
            panel.set(created);
        });
        Thread.sleep(400);
        SwingUtilities.invokeAndWait(() -> assertEquals("No image available",
                label(panel.get(), "recipe-detail-image-message").getText()));
    }

    @Test
    void scaleKeepsAnUnmeasurableImageAndIgnoresAStaleWorker() throws Exception {
        Method scale = RecipesPanel.class.getDeclaredMethod(
                "scale", Image.class, int.class, int.class);
        scale.setAccessible(true);
        Image original = new UnmeasurableImage();
        Image result = (Image) scale.invoke(null, original, 120, 80);
        assertSame(original, result);

        Image scaled = (Image) scale.invoke(null,
                new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB), 120, 80);
        assertEquals(8, scaled.getWidth(null));

        SwingUtilities.invokeAndWait(() -> {
            RecipesPanel panel = layout(new RecipesPanel());
            panel.setRecipes(List.of(recipe("one", "One", null, 1,
                    "https://127.0.0.1:1/first.png", List.of("A"), List.of("B"))));
            click(find(panel, "recipe-card-one"));
            panel.setRecipes(List.of(recipe("two", "Two", null, 1, null,
                    List.of("A"), List.of("B"))));
            click(find(panel, "recipe-card-two"));
        });
        Thread.sleep(300);
    }

    private RecipesPanel layout(RecipesPanel panel) {
        JFrame frame = new JFrame();
        frames.add(frame);
        frame.setContentPane(panel);
        frame.setSize(1100, 700);
        frame.addNotify();
        frame.validate();
        return panel;
    }

    private static RecipeDisplayData online(String mealId) {
        return new RecipeDisplayData(
                "themealdb-" + mealId, "Online meal", "Vegetarian", null, null,
                List.of("Pasta"), List.of("Boil"),
                "TheMealDB", mealId, true);
    }

    private static Recipe entity(String id) {
        return new Recipe(id, "Morning oats",
                List.of(new Ingredient("oats", 80.0, "g")),
                List.of("Simmer until soft"),
                null,
                2);
    }

    private static RecipeDisplayData recipe(String id, String name, String category,
                                            Integer servings, String imageUrl,
                                            List<String> ingredients,
                                            List<String> instructions) {
        return new RecipeDisplayData(id, name, category, servings, imageUrl,
                ingredients, instructions);
    }

    private static void click(Component component) {
        MouseEvent event = new MouseEvent(component, MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(), 0, 4, 4, 1, false);
        for (MouseListener listener : component.getMouseListeners()) {
            listener.mouseClicked(event);
        }
    }

    private static void paintTree(Component component) {
        if (component == null) {
            return;
        }
        int width = Math.max(40, component.getWidth());
        int height = Math.max(40, component.getHeight());
        component.setSize(width, height);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        component.paint(image.getGraphics());
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                paintTree(child);
            }
        }
    }

    private static JLabel label(Component root, String name) {
        return (JLabel) find(root, name);
    }

    private static String text(Component root, String name) {
        StringBuilder builder = new StringBuilder();
        appendText(find(root, name), builder);
        return builder.toString();
    }

    private static void appendText(Component component, StringBuilder builder) {
        if (component instanceof JLabel) {
            builder.append(((JLabel) component).getText()).append('\n');
        }
        else if (component instanceof javax.swing.JTextArea) {
            builder.append(((javax.swing.JTextArea) component).getText()).append('\n');
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                appendText(child, builder);
            }
        }
    }

    private static Component find(Component component, String name) {
        if (component == null) {
            return null;
        }
        if (name.equals(component.getName())) {
            return component;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                Component found = find(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static DocumentEvent changeEvent(Document document) {
        return new DocumentEvent() {
            @Override
            public int getOffset() {
                return 0;
            }

            @Override
            public int getLength() {
                return 0;
            }

            @Override
            public Document getDocument() {
                return document;
            }

            @Override
            public EventType getType() {
                return EventType.CHANGE;
            }

            @Override
            public ElementChange getChange(javax.swing.text.Element element) {
                return null;
            }
        };
    }

    private static final class UnmeasurableImage extends Image {
        @Override
        public int getWidth(ImageObserver observer) {
            return 0;
        }

        @Override
        public int getHeight(ImageObserver observer) {
            return 0;
        }

        @Override
        public java.awt.Graphics getGraphics() {
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).getGraphics();
        }

        @Override
        public Object getProperty(String name, ImageObserver observer) {
            return UndefinedProperty;
        }

        @Override
        public java.awt.image.ImageProducer getSource() {
            return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).getSource();
        }
    }
}
