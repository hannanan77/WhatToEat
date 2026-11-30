package view.recipe_library;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;

import view.UiTheme;

/** One cooking step: a number badge and wrapped body, stretched to the column width. */
final class InstructionCard extends JPanel {

    private static final int BADGE = 28;
    private static final int PAD = 12;

    private final JTextArea body;

    InstructionCard(int number, String text) {
        super(new BorderLayout(UiTheme.SPACE_MD, 0));
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        setBorder(BorderFactory.createEmptyBorder(PAD, PAD, PAD, 0));
        add(new NumberBadge(number), BorderLayout.WEST);
        body = new JTextArea(text);
        body.setFont(UiTheme.BODY_FONT);
        body.setForeground(UiTheme.TEXT_PRIMARY);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setEditable(false);
        body.setOpaque(false);
        body.setFocusable(false);
        body.setBorder(BorderFactory.createEmptyBorder());
        add(body, BorderLayout.CENTER);
    }

    @Override
    public Dimension getPreferredSize() {
        int width = availableWidth();
        int textWidth = Math.max(80, width - BADGE - UiTheme.SPACE_MD - PAD);
        body.setSize(textWidth, Short.MAX_VALUE);
        int height = Math.max(BADGE, body.getPreferredSize().height) + PAD * 2;
        return new Dimension(width, height);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D graphics2D = (Graphics2D) graphics.create();
        graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics2D.setColor(UiTheme.SURFACE);
        graphics2D.fillRoundRect(0, 0, getWidth(), getHeight(),
                EditorialTheme.CORNER_ARC / 2, EditorialTheme.CORNER_ARC / 2);
        graphics2D.dispose();
        super.paintComponent(graphics);
    }

    private int availableWidth() {
        if (getParent() != null && getParent().getWidth() > 0) {
            return getParent().getWidth();
        }
        return Math.max(getWidth(), 360);
    }

    private static final class NumberBadge extends JPanel {
        private final String label;

        NumberBadge(int number) {
            this.label = Integer.toString(number);
            setOpaque(false);
            setPreferredSize(new Dimension(BADGE, BADGE));
            setMinimumSize(new Dimension(BADGE, BADGE));
            setMaximumSize(new Dimension(BADGE, BADGE));
            JLabel text = new JLabel(label, SwingConstants.CENTER);
            text.setName("recipe-detail-step-number");
            text.setFont(UiTheme.SMALL_LABEL_FONT);
            text.setForeground(UiTheme.BUTTON_PRIMARY_TEXT);
            setLayout(new java.awt.BorderLayout());
            add(text, java.awt.BorderLayout.CENTER);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D graphics2D = (Graphics2D) graphics.create();
            graphics2D.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics2D.setColor(UiTheme.SECONDARY);
            graphics2D.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
            graphics2D.dispose();
            super.paintComponent(graphics);
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(UiTheme.SMALL_LABEL_FONT);
            int size = Math.max(BADGE, metrics.stringWidth(label) + 12);
            return new Dimension(size, size);
        }
    }
}
