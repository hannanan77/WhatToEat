package view.recipe_library;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

import interface_adapter.recipe_library.RecipeDisplayData;
import view.UiTheme;

/**
 * One recipe summary in the browsing list.
 */
final class RecipeCard extends JPanel {

    static int dismissDurationMillis = 280;

    private final String recipeId;
    private final boolean frame;
    private boolean selected;
    private boolean hovered;
    private boolean dismissing;
    private float toss;
    private Timer dismissTimer;

    RecipeCard(RecipeDisplayData recipe, Runnable onSelect) {
        this(recipe, onSelect, null);
    }

    RecipeCard(RecipeDisplayData recipe, Runnable onSelect, Runnable onDelete) {
        this(recipe.getId(), false);
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(label(recipe.getName(), UiTheme.SECTION_HEADING_FONT,
                UiTheme.TEXT_PRIMARY, "recipe-card-name-" + recipeId));
        text.add(Box.createVerticalStrut(UiTheme.SPACE_SM));
        text.add(label(categoryText(recipe.getCategory()),
                UiTheme.BODY_FONT, UiTheme.TEXT_SECONDARY,
                "recipe-card-category-" + recipeId));
        text.add(Box.createVerticalStrut(UiTheme.SPACE_XS));
        text.add(label(servingsText(recipe.getServings()),
                UiTheme.LABEL_FONT, UiTheme.SECONDARY,
                "recipe-card-servings-" + recipeId));
        add(text, BorderLayout.CENTER);
        if (onDelete != null) {
            add(deleteControl(onDelete), BorderLayout.EAST);
        }
        installPointer(this, pointer(onSelect));
    }

    /** A card outline with empty bars and no recipe content. */
    static RecipeCard emptyFrame(String frameId, Runnable onSelect) {
        RecipeCard card = new RecipeCard(frameId, true);
        JPanel text = new JPanel();
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.setOpaque(false);
        text.add(bar(168, 14, UiTheme.TEXT_PRIMARY));
        text.add(Box.createVerticalStrut(UiTheme.SPACE_MD));
        text.add(bar(96, 10, UiTheme.TEXT_SECONDARY));
        text.add(Box.createVerticalStrut(UiTheme.SPACE_SM));
        text.add(bar(72, 10, UiTheme.SECONDARY));
        card.add(text, BorderLayout.CENTER);
        card.installPointer(card, card.pointer(onSelect));
        return card;
    }

    private RecipeCard(String recipeId, boolean frame) {
        this.recipeId = recipeId;
        this.frame = frame;
        setName("recipe-card-" + recipeId);
        setLayout(new BorderLayout());
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(
                UiTheme.SPACE_LG, UiTheme.CARD_PADDING,
                UiTheme.SPACE_LG, UiTheme.CARD_PADDING));
        setAlignmentX(LEFT_ALIGNMENT);
        refreshColors();
    }

    private MouseAdapter pointer(Runnable onSelect) {
        return new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                hovered = true;
                refreshColors();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                Component source = (Component) event.getSource();
                java.awt.Point point = javax.swing.SwingUtilities.convertPoint(
                        source, event.getPoint(), RecipeCard.this);
                if (!contains(point)) {
                    hovered = false;
                    refreshColors();
                }
            }

            @Override
            public void mouseClicked(MouseEvent event) {
                if (!dismissing) {
                    onSelect.run();
                }
            }
        };
    }

    private JPanel deleteControl(Runnable onDelete) {
        TrashIconButton button = new TrashIconButton("recipe-card-delete-" + recipeId);
        button.setAction(event -> dismiss(onDelete));
        JPanel holder = new JPanel(new GridBagLayout());
        holder.setOpaque(false);
        holder.setName("recipe-card-delete-holder-" + recipeId);
        holder.add(button);
        return holder;
    }

    private void dismiss(Runnable onDelete) {
        if (dismissing) {
            return;
        }
        dismissing = true;
        if (dismissDurationMillis <= 0) {
            onDelete.run();
            return;
        }
        long started = System.currentTimeMillis();
        dismissTimer = new Timer(16, event -> {
            float elapsed = (System.currentTimeMillis() - started) / (float) dismissDurationMillis;
            toss = Math.min(1f, elapsed);
            repaint();
            if (toss >= 1f) {
                dismissTimer.stop();
                onDelete.run();
            }
        });
        dismissTimer.start();
    }

    String getRecipeId() {
        return recipeId;
    }

    boolean isFrame() {
        return frame;
    }

    void setSelected(boolean selected) {
        this.selected = selected;
        refreshColors();
    }

    @Override
    public Dimension getMaximumSize() {
        Dimension preferred = getPreferredSize();
        return new Dimension(Integer.MAX_VALUE, preferred.height);
    }

    @Override
    protected void paintChildren(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        applyToss(graphics2D);
        super.paintChildren(graphics2D);
        graphics2D.dispose();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        applyToss(graphics2D);
        graphics2D.setColor(getBackground());
        graphics2D.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                EditorialTheme.CORNER_ARC, EditorialTheme.CORNER_ARC);
        graphics2D.setColor(selected ? UiTheme.SECONDARY : UiTheme.BORDER);
        if (selected) {
            graphics2D.setStroke(new java.awt.BasicStroke(UiTheme.FOCUS_WIDTH));
        }
        graphics2D.drawRoundRect(1, 1, getWidth() - 4, getHeight() - 4,
                EditorialTheme.CORNER_ARC, EditorialTheme.CORNER_ARC);
        graphics2D.dispose();
        super.paintComponent(graphics);
    }

    private void refreshColors() {
        if (selected && hovered) {
            setBackground(EditorialTheme.CARD_SELECTED_HOVER);
        }
        else if (selected) {
            setBackground(EditorialTheme.CARD_SELECTED);
        }
        else if (hovered) {
            setBackground(EditorialTheme.CARD_HOVER);
        }
        else {
            setBackground(EditorialTheme.CARD);
        }
        repaint();
    }

    private void applyToss(Graphics2D graphics2D) {
        if (toss <= 0f) {
            return;
        }
        float eased = 1f - (1f - toss) * (1f - toss);
        graphics2D.setComposite(AlphaComposite.SrcOver.derive(Math.max(0f, 1f - eased)));
        graphics2D.transform(AffineTransform.getTranslateInstance(36 * eased, -8 * eased));
        graphics2D.rotate(0.10 * eased, getWidth() / 2.0, getHeight() / 2.0);
    }

    private void installPointer(Component component, MouseAdapter pointer) {
        if (isDeleteControl(component)) {
            return;
        }
        component.addMouseListener(pointer);
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                installPointer(child, pointer);
            }
        }
    }

    private static boolean isDeleteControl(Component component) {
        String name = component.getName();
        return name != null && name.startsWith("recipe-card-delete");
    }

    private static JPanel bar(int width, int height, java.awt.Color color) {
        JPanel bar = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D graphics2D = (Graphics2D) graphics.create();
                graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                graphics2D.setColor(getBackground());
                graphics2D.fillRoundRect(0, 0, getWidth(), getHeight(),
                        getHeight(), getHeight());
                graphics2D.dispose();
            }
        };
        bar.setOpaque(false);
        bar.setBackground(color);
        bar.setPreferredSize(new Dimension(width, height));
        bar.setMaximumSize(new Dimension(width, height));
        bar.setMinimumSize(new Dimension(width, height));
        bar.setAlignmentX(LEFT_ALIGNMENT);
        return bar;
    }

    private static JLabel label(String text, Font font, java.awt.Color color, String name) {
        JLabel label = new JLabel(text);
        label.setName(name);
        label.setFont(font);
        label.setForeground(color);
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    static String categoryText(String category) {
        if (category == null || category.isBlank()) {
            return "No category";
        }
        return category;
    }

    static String servingsText(Integer servings) {
        if (servings == null) {
            return "Servings unavailable";
        }
        if (servings == 1) {
            return "1 serving";
        }
        return servings + " servings";
    }
}
