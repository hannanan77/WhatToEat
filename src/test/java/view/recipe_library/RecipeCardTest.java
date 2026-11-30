package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import interface_adapter.recipe_library.RecipeDisplayData;

class RecipeCardTest {

    @Test
    void listCardSelectsOnClickAndDeletesFromTheTrashIcon() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            int previous = RecipeCard.dismissDurationMillis;
            RecipeCard.dismissDurationMillis = 0;
            try {
                AtomicInteger selections = new AtomicInteger();
                AtomicInteger deletions = new AtomicInteger();
                RecipeDisplayData recipe = new RecipeDisplayData(
                        "salad", "Herb salad", null, null, null,
                        List.of("Mixed herbs"), List.of("Toss gently"));
                RecipeCard card = new RecipeCard(recipe, selections::incrementAndGet,
                        deletions::incrementAndGet);

                assertEquals("Herb salad", text(card, "recipe-card-name-salad"));
                assertEquals("No category", text(card, "recipe-card-category-salad"));
                assertEquals("Servings unavailable", text(card, "recipe-card-servings-salad"));
                assertNotNull(find(card, "recipe-card-delete-salad"));

                click(card);
                assertEquals(1, selections.get());
                assertEquals(0, deletions.get());

                ((TrashIconButton) find(card, "recipe-card-delete-salad")).click();
                assertEquals(1, selections.get());
                assertEquals(1, deletions.get());
            }
            finally {
                RecipeCard.dismissDurationMillis = previous;
            }
        });
    }

    @Test
    void twoArgCardHasNoTrashAndReportsASingleServing() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeDisplayData recipe = new RecipeDisplayData(
                    "oats", "Morning oats", "Breakfast", 1, null,
                    List.of("Oats"), List.of("Cook"));
            RecipeCard card = new RecipeCard(recipe, () -> { });
            assertEquals("1 serving", text(card, "recipe-card-servings-oats"));
            assertEquals("Breakfast", text(card, "recipe-card-category-oats"));
            assertEquals(null, find(card, "recipe-card-delete-oats"));
            assertEquals("oats", card.getRecipeId());
            assertFalse(card.isFrame());
            assertEquals(Integer.MAX_VALUE, card.getMaximumSize().width);
        });
    }

    @Test
    void selectedHoverAndExitPaintTheCardStates() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RecipeCard card = shown(new RecipeCard(recipe("oats"), () -> { }, () -> { }));
            card.setSelected(true);
            mouse(card, MouseEvent.MOUSE_ENTERED, 4, 4);
            assertEquals(EditorialTheme.CARD_SELECTED_HOVER, card.getBackground());
            mouse(card, MouseEvent.MOUSE_EXITED, 4, 4);
            assertEquals(EditorialTheme.CARD_SELECTED_HOVER, card.getBackground());
            mouse(card, MouseEvent.MOUSE_EXITED, -20, -20);
            assertEquals(EditorialTheme.CARD_SELECTED, card.getBackground());
            paint(card);
        });
    }

    @Test
    void emptyFramePaintsPlaceholderBars() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicInteger selections = new AtomicInteger();
            RecipeCard card = shown(RecipeCard.emptyFrame("frame-1", selections::incrementAndGet));
            assertTrue(card.isFrame());
            click(card);
            assertEquals(1, selections.get());
            paint(card);
            for (Component child : ((Container) card.getComponent(0)).getComponents()) {
                paint(child);
            }
        });
    }

    @Test
    void tossAnimationDeletesOnceAndIgnoresClicksWhileFlying() throws Exception {
        int previous = RecipeCard.dismissDurationMillis;
        RecipeCard.dismissDurationMillis = 60;
        CountDownLatch deleted = new CountDownLatch(1);
        AtomicInteger selections = new AtomicInteger();
        RecipeCard[] cards = new RecipeCard[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                cards[0] = shown(new RecipeCard(recipe("soup"),
                        selections::incrementAndGet, deleted::countDown));
                TrashIconButton trash = (TrashIconButton) find(cards[0], "recipe-card-delete-soup");
                trash.click();
                trash.click();
                click(cards[0]);
            });
            Thread.sleep(25);
            SwingUtilities.invokeAndWait(() -> paint(cards[0]));
            assertTrue(deleted.await(1, TimeUnit.SECONDS));
            assertEquals(0, selections.get());
        }
        finally {
            RecipeCard.dismissDurationMillis = previous;
        }
    }

    private static RecipeDisplayData recipe(String id) {
        return new RecipeDisplayData(id, id + " name", "Lunch", 2, null,
                List.of("Item"), List.of("Cook"));
    }

    private static RecipeCard shown(RecipeCard card) {
        card.setSize(new Dimension(320, 96));
        card.doLayout();
        JFrame frame = new JFrame();
        frame.setContentPane(card);
        frame.pack();
        frame.addNotify();
        frame.validate();
        return card;
    }

    private static void paint(Component component) {
        Dimension size = component.getSize();
        if (size.width <= 0 || size.height <= 0) {
            component.setSize(component.getPreferredSize());
            size = component.getSize();
        }
        BufferedImage image = new BufferedImage(
                Math.max(1, size.width), Math.max(1, size.height), BufferedImage.TYPE_INT_ARGB);
        component.paint(image.getGraphics());
    }

    private static void click(Component component) {
        mouse(component, MouseEvent.MOUSE_CLICKED, 4, 4);
    }

    private static void mouse(Component component, int eventId, int x, int y) {
        MouseEvent event = new MouseEvent(component, eventId, System.currentTimeMillis(),
                0, x, y, 1, false);
        for (MouseListener listener : component.getMouseListeners()) {
            if (eventId == MouseEvent.MOUSE_ENTERED) {
                listener.mouseEntered(event);
            }
            else if (eventId == MouseEvent.MOUSE_EXITED) {
                listener.mouseExited(event);
            }
            else if (eventId == MouseEvent.MOUSE_CLICKED) {
                listener.mouseClicked(event);
            }
        }
    }

    private static String text(Component root, String name) {
        Component found = find(root, name);
        return found instanceof javax.swing.JLabel
                ? ((javax.swing.JLabel) found).getText() : null;
    }

    private static Component find(Component component, String name) {
        if (component != null && name.equals(component.getName())) {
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
}
