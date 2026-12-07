package view.recipe_library;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JComponent;
import javax.swing.Timer;
import view.UiTheme;

/**
 * Compact recycle-bin control. The lid lifts and the icon grows on hover.
 */
final class TrashIconButton extends JComponent {

    private static final int SIZE = 34;
    private static final int FRAME_MS = 16;

    private final Timer motion = new Timer(FRAME_MS, event -> tick());
    private float hover;
    private float press;
    private float wiggle;
    private boolean hovered;
    private boolean pressed;
    private ActionListener action;

    TrashIconButton(String name) {
        setName(name);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setToolTipText("Delete recipe");
        setFocusable(true);
        MouseAdapter pointer = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                hovered = true;
                motion.start();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                hovered = false;
                pressed = false;
                motion.start();
            }

            @Override
            public void mousePressed(MouseEvent event) {
                if (event.getButton() == MouseEvent.BUTTON1) {
                    pressed = true;
                    motion.start();
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                boolean inside = contains(event.getPoint());
                boolean wasPressed = pressed;
                pressed = false;
                motion.start();
                if (wasPressed && inside && event.getButton() == MouseEvent.BUTTON1) {
                    fireAction();
                }
            }
        };
        addMouseListener(pointer);
    }

    void setAction(ActionListener action) {
        this.action = action;
    }

    void click() {
        fireAction();
    }

    private void fireAction() {
        if (action != null && isEnabled()) {
            action.actionPerformed(null);
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(SIZE, SIZE);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    private void tick() {
        hover = step(hover, hovered ? 1f : 0f, 0.22f);
        press = step(press, pressed ? 1f : 0f, 0.35f);
        if (hovered) {
            wiggle += 0.38f;
        } else {
            wiggle *= 0.72f;
        }
        repaint();
        if (!hovered && !pressed && hover < 0.01f && press < 0.01f && Math.abs(wiggle) < 0.05f) {
            hover = 0f;
            press = 0f;
            wiggle = 0f;
            motion.stop();
        }
    }

    private static float step(float current, float target, float speed) {
        return current + (target - current) * speed;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        int width = getWidth();
        int height = getHeight();
        float scale = 1f + 0.12f * hover - 0.08f * press;
        final double swing = Math.sin(wiggle) * 0.10 * hover;

        if (hover > 0.02f) {
            Color wash = new Color(UiTheme.ERROR.getRed(), UiTheme.ERROR.getGreen(),
                    UiTheme.ERROR.getBlue(), Math.round(28 + 36 * hover));
            graphics2D.setColor(wash);
            graphics2D.fillRoundRect(1, 1, width - 2, height - 2, 14, 14);
        }

        final AffineTransform transform = graphics2D.getTransform();
        graphics2D.translate(width / 2.0, height / 2.0);
        graphics2D.scale(scale, scale);
        graphics2D.rotate(swing);
        graphics2D.translate(-width / 2.0, -height / 2.0);
        paintBin(graphics2D, width, height);
        graphics2D.setTransform(transform);
        graphics2D.dispose();
    }

    private void paintBin(Graphics2D graphics2D, int width, int height) {
        Color color = mix(UiTheme.TEXT_SECONDARY, UiTheme.ERROR, hover);
        graphics2D.setColor(color);
        graphics2D.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        float centerX = width / 2f;
        float centerY = height / 2f + 1.5f;
        float bodyWidth = 11f;
        float bodyHeight = 12f;
        float bodyLeft = centerX - bodyWidth / 2f;
        float bodyTop = centerY - 2f;
        graphics2D.draw(new RoundRectangle2D.Float(
                bodyLeft, bodyTop, bodyWidth, bodyHeight, 3.5f, 3.5f));
        graphics2D.drawLine(Math.round(centerX - 2), Math.round(bodyTop + 3),
                Math.round(centerX - 2), Math.round(bodyTop + bodyHeight - 3));
        graphics2D.drawLine(Math.round(centerX + 2), Math.round(bodyTop + 3),
                Math.round(centerX + 2), Math.round(bodyTop + bodyHeight - 3));

        AffineTransform previous = graphics2D.getTransform();
        float lidLift = -4.2f * hover;
        graphics2D.translate(centerX, bodyTop - 1);
        graphics2D.rotate(-0.42 * hover);
        graphics2D.translate(-centerX, -(bodyTop - 1) + lidLift);
        graphics2D.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics2D.drawLine(Math.round(bodyLeft - 1.5f), Math.round(bodyTop - 1),
                Math.round(bodyLeft + bodyWidth + 1.5f), Math.round(bodyTop - 1));
        graphics2D.drawLine(Math.round(centerX - 2.4f), Math.round(bodyTop - 5),
                Math.round(centerX + 2.4f), Math.round(bodyTop - 5));
        graphics2D.drawLine(Math.round(centerX - 2.4f), Math.round(bodyTop - 5),
                Math.round(centerX - 2.4f), Math.round(bodyTop - 1));
        graphics2D.drawLine(Math.round(centerX + 2.4f), Math.round(bodyTop - 5),
                Math.round(centerX + 2.4f), Math.round(bodyTop - 1));
        graphics2D.setTransform(previous);
    }

    private static Color mix(Color from, Color to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * t);
        int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * t);
        int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * t);
        return new Color(red, green, blue);
    }
}
