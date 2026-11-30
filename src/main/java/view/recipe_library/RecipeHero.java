package view.recipe_library;

import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

import javax.swing.ImageIcon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import view.UiTheme;

/** Square recipe photo for the top-right of the detail pane. */
final class RecipeHero extends JPanel {

    static final int SIZE = 220;

    private final JLabel message = new JLabel("No image available", SwingConstants.CENTER);
    private Image photo;

    RecipeHero() {
        setName("recipe-detail-image");
        setLayout(new java.awt.BorderLayout());
        setOpaque(true);
        setBackground(EditorialTheme.IMAGE_WELL);
        setPreferredSize(new Dimension(SIZE, SIZE));
        setMinimumSize(new Dimension(SIZE, SIZE));
        setMaximumSize(new Dimension(SIZE, SIZE));
        message.setName("recipe-detail-image-message");
        message.setForeground(UiTheme.TEXT_SECONDARY);
        message.setFont(UiTheme.BODY_FONT);
        add(message, java.awt.BorderLayout.CENTER);
    }

    void show(Image image) {
        photo = image;
        if (image == null) {
            message.setIcon(null);
            message.setText("No image available");
            message.setVisible(true);
        }
        else {
            message.setText("");
            message.setIcon(new ImageIcon(image));
            message.setVisible(false);
        }
        revalidate();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics2D.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int arc = EditorialTheme.CORNER_ARC;
        graphics2D.setColor(getBackground());
        graphics2D.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
        if (photo != null) {
            graphics2D.setClip(new RoundRectangle2D.Float(
                    0, 0, getWidth(), getHeight(), arc, arc));
            drawContain(graphics2D, photo, getWidth(), getHeight());
        }
        graphics2D.dispose();
    }

    static void drawContain(Graphics2D graphics, Image photo, int width, int height) {
        int sourceWidth = photo.getWidth(null);
        int sourceHeight = photo.getHeight(null);
        if (sourceWidth <= 0 || sourceHeight <= 0 || width <= 0 || height <= 0) {
            return;
        }
        double scale = Math.min(width / (double) sourceWidth, height / (double) sourceHeight);
        int drawWidth = Math.max(1, (int) Math.round(sourceWidth * scale));
        int drawHeight = Math.max(1, (int) Math.round(sourceHeight * scale));
        int x = (width - drawWidth) / 2;
        int y = (height - drawHeight) / 2;
        graphics.drawImage(photo, x, y, drawWidth, drawHeight, null);
    }
}
