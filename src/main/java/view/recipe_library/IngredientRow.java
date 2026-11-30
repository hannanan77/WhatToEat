package view.recipe_library;

import java.awt.BorderLayout;
import java.awt.Dimension;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

import view.UiTheme;

/**
 * One ingredient on a shared grid: amount stays in a fixed column so row
 * spacing does not jump with the length of the name.
 */
final class IngredientRow extends JPanel {

    private static final int AMOUNT_WIDTH = 92;
    private static final int ROW_PAD = 10;

    IngredientRow(IngredientLine line) {
        super(new BorderLayout(UiTheme.SPACE_MD, 0));
        setOpaque(false);
        setAlignmentX(LEFT_ALIGNMENT);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(ROW_PAD, 0, ROW_PAD, 0)));

        JLabel amount = new JLabel(line.amount() == null ? "" : line.amount());
        amount.setFont(UiTheme.LABEL_FONT);
        amount.setForeground(UiTheme.SECONDARY);
        amount.setHorizontalAlignment(SwingConstants.RIGHT);
        amount.setVerticalAlignment(SwingConstants.TOP);
        amount.setPreferredSize(new Dimension(AMOUNT_WIDTH, 18));
        amount.setMinimumSize(new Dimension(AMOUNT_WIDTH, 18));

        JPanel copy = new JPanel();
        copy.setOpaque(false);
        copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
        JLabel name = new JLabel(line.name());
        name.setFont(UiTheme.BODY_FONT);
        name.setForeground(UiTheme.TEXT_PRIMARY);
        name.setAlignmentX(LEFT_ALIGNMENT);
        copy.add(name);
        if (line.note() != null && !line.note().isBlank()) {
            JLabel note = new JLabel(line.note());
            note.setFont(UiTheme.CAPTION_FONT);
            note.setForeground(UiTheme.TEXT_SECONDARY);
            note.setAlignmentX(LEFT_ALIGNMENT);
            copy.add(note);
        }
        add(amount, BorderLayout.WEST);
        add(copy, BorderLayout.CENTER);
    }

    @Override
    public Dimension getMaximumSize() {
        return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
    }
}
