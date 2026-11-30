package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Dimension;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;

import view.UiTheme;

import org.junit.jupiter.api.Test;

class EditorialScrollContentTest {

    @Test
    void onlyTheShortListStretchesToTheViewport() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JFrame frame = new JFrame();
            try {
                EditorialScrollContent detail = new EditorialScrollContent(false);
                JScrollPane detailScroll = new JScrollPane(detail);
                frame.setContentPane(detailScroll);
                frame.setSize(400, 300);
                frame.addNotify();
                frame.validate();
                assertTrue(detail.getScrollableTracksViewportWidth());
                assertFalse(detail.getScrollableTracksViewportHeight());

                EditorialScrollContent list = new EditorialScrollContent();
                frame.setContentPane(new JScrollPane(list));
                frame.validate();
                assertTrue(list.getScrollableTracksViewportHeight());
                assertEquals(list.getPreferredSize(), list.getPreferredScrollableViewportSize());
                java.awt.Rectangle visible = new java.awt.Rectangle(0, 0, 200, 10);
                assertEquals(UiTheme.SCROLL_INCREMENT,
                        list.getScrollableUnitIncrement(visible, 1, 1));
                assertEquals(UiTheme.SCROLL_INCREMENT,
                        list.getScrollableBlockIncrement(visible, 1, 1));
                visible.height = 80;
                assertEquals(80 - UiTheme.SCROLL_INCREMENT,
                        list.getScrollableBlockIncrement(visible, 1, 1));

                list.setPreferredSize(new Dimension(100, 2000));
                frame.validate();
                assertFalse(list.getScrollableTracksViewportHeight());

                EditorialScrollContent loose = new EditorialScrollContent(true);
                assertFalse(loose.getScrollableTracksViewportHeight());
            }
            finally {
                frame.dispose();
            }
        });
    }
}
