package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class TrashIconButtonTest {

    @Test
    void sizesStaySquareAndClicksFireOnlyFromThePrimaryButton() throws Exception {
        AtomicInteger clicks = new AtomicInteger();
        TrashIconButton button = new TrashIconButton("recipe-card-delete-oats");
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(new Dimension(34, 34), button.getPreferredSize());
            assertEquals(button.getPreferredSize(), button.getMinimumSize());
            assertEquals(button.getPreferredSize(), button.getMaximumSize());
            button.setSize(34, 34);
            button.paint(new BufferedImage(34, 34, BufferedImage.TYPE_INT_ARGB).getGraphics());

            button.click();
            assertEquals(0, clicks.get());

            button.setAction(event -> clicks.incrementAndGet());
            button.setEnabled(false);
            button.click();
            assertEquals(0, clicks.get());

            button.setEnabled(true);
            mouse(button, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON3, 8, 8);
            mouse(button, MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON3, 8, 8);
            assertEquals(0, clicks.get());

            mouse(button, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, 8, 8);
            mouse(button, MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON1, 40, 40);
            assertEquals(0, clicks.get());

            mouse(button, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, 8, 8);
            mouse(button, MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON3, 8, 8);
            assertEquals(0, clicks.get());

            mouse(button, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, 8, 8);
            mouse(button, MouseEvent.MOUSE_RELEASED, MouseEvent.BUTTON1, 8, 8);
            assertEquals(1, clicks.get());
        });
    }

    @Test
    void hoverPressAndExitAnimateThePaintedIcon() throws Exception {
        TrashIconButton button = new TrashIconButton("recipe-card-delete-salad");
        SwingUtilities.invokeAndWait(() -> {
            button.setSize(34, 34);
            mouse(button, MouseEvent.MOUSE_ENTERED, MouseEvent.BUTTON1, 8, 8);
            mouse(button, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, 8, 8);
        });
        Thread.sleep(80);
        BufferedImage hovered = new BufferedImage(34, 34, BufferedImage.TYPE_INT_ARGB);
        SwingUtilities.invokeAndWait(() -> {
            button.paint(hovered.getGraphics());
            mouse(button, MouseEvent.MOUSE_EXITED, MouseEvent.BUTTON1, -8, -8);
        });
        Thread.sleep(120);
        BufferedImage rested = new BufferedImage(34, 34, BufferedImage.TYPE_INT_ARGB);
        SwingUtilities.invokeAndWait(() -> button.paint(rested.getGraphics()));
        assertTrue(hovered.getRGB(17, 17) != 0 || hovered.getRGB(10, 8) != 0);
        assertNotEquals(hovered.getRGB(6, 6), rested.getRGB(6, 6));
    }

    private static void mouse(TrashIconButton button, int id, int mouseButton, int x, int y) {
        button.dispatchEvent(new MouseEvent(button, id, System.currentTimeMillis(),
                0, x, y, 1, false, mouseButton));
    }
}
