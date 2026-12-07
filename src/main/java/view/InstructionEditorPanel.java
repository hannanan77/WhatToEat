package view;

import interface_adapter.add_recipe.instructions.AddInstructionCommand;
import interface_adapter.add_recipe.instructions.DeleteInstructionCommand;
import interface_adapter.add_recipe.instructions.InstructionDraft;
import interface_adapter.add_recipe.instructions.InstructionHistory;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import view.components.RoundedBorder;
import view.components.ThemeButton;

/**
 * Displays an instruction draft and invokes commands for structural edits.
 */
public final class InstructionEditorPanel extends JPanel {

  private InstructionDraft draft = new InstructionDraft();
  private final InstructionHistory history = new InstructionHistory();

  private final JPanel rows = new JPanel();
  private final JButton undoButton = new ThemeButton("Undo", false);
  private final List<JTextArea> textFields = new ArrayList<>();
  private final List<JButton> addButtons = new ArrayList<>();
  private final List<JButton> deleteButtons = new ArrayList<>();

  private Runnable changeListener = () -> {};
  private boolean editingEnabled = true;

  /**
   * Creates an editor containing one empty step.
   */
  public InstructionEditorPanel() {
    super(new BorderLayout(0, UiTheme.SPACE_MD));
    setOpaque(false);

    rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
    rows.setOpaque(false);
    add(rows, BorderLayout.CENTER);

    JPanel toolbar = new JPanel(
        new FlowLayout(FlowLayout.RIGHT, 0, 0));
    toolbar.setOpaque(false);

    undoButton.setToolTipText(
        "Undo the last step addition or deletion.");
    undoButton.addActionListener(event -> {
      if (editingEnabled && history.canUndo()) {
        history.undo();
        refreshRows();
        changeListener.run();
      }
    });

    toolbar.add(undoButton);
    add(toolbar, BorderLayout.SOUTH);

    refreshRows();
  }

  /**
   * Returns a snapshot of the steps in their displayed order.
   */
  public List<String> getSteps() {
    return draft.getSteps();
  }

  /**
   * Registers a callback for clearing validation feedback.
   */
  public void setChangeListener(Runnable listener) {
    changeListener = Objects.requireNonNull(listener);
  }

  /**
   * Clears both the draft and undo history after a successful save.
   */
  public void reset() {
    history.clear();
    draft = new InstructionDraft();
    refreshRows();
    changeListener.run();
  }

  /**
   * Prevents changes while a recipe is being saved.
   */
  public void setEditingEnabled(boolean enabled) {
    editingEnabled = enabled;
    updateEnabledState();
  }

  /**
   * Returns the first text field for validation focus.
   */
  public JTextArea getFirstTextField() {
    return textFields.get(0);
  }

  private void refreshRows() {
    rows.removeAll();
    textFields.clear();
    addButtons.clear();
    deleteButtons.clear();

    for (int index = 0; index < draft.size(); index++) {
      if (index > 0) {
        rows.add(Box.createVerticalStrut(UiTheme.SPACE_MD));
      }
      rows.add(createStepRow(index));
    }

    updateEnabledState();
    rows.revalidate();
    rows.repaint();
  }

  private JPanel createStepRow(int index) {
    JPanel row = new JPanel(
        new BorderLayout(0, UiTheme.SPACE_SM));
    row.setOpaque(false);
    row.setAlignmentX(LEFT_ALIGNMENT);

    JLabel label = new JLabel("Step " + (index + 1));
    label.setFont(UiTheme.LABEL_FONT);
    label.setForeground(UiTheme.TEXT_PRIMARY);

    JPanel header = new JPanel(
        new BorderLayout(UiTheme.SPACE_SM, 0));
    header.setOpaque(false);
    header.add(label, BorderLayout.WEST);

    JButton addButton = new ThemeButton("Add below", false);
    JButton deleteButton = new ThemeButton("Delete", false);

    addButton.addActionListener(event -> {
      if (!editingEnabled) {
        return;
      }
      history.execute(new AddInstructionCommand(draft, index + 1));
      refreshRows();
      textFields.get(index + 1).requestFocusInWindow();
      changeListener.run();
    });

    deleteButton.addActionListener(event -> {
      if (!editingEnabled || draft.size() == 1) {
        return;
      }
      history.execute(new DeleteInstructionCommand(draft, index));
      refreshRows();
      textFields.get(Math.min(index, draft.size() - 1))
          .requestFocusInWindow();
      changeListener.run();
    });

    JPanel buttons = new JPanel(
        new FlowLayout(FlowLayout.RIGHT, UiTheme.SPACE_SM, 0));
    buttons.setOpaque(false);
    buttons.add(addButton);
    buttons.add(deleteButton);
    header.add(buttons, BorderLayout.EAST);

    JTextArea input = new JTextArea(draft.getStep(index), 3, 20);
    input.setFont(UiTheme.BODY_FONT);
    input.setForeground(UiTheme.TEXT_PRIMARY);
    input.setBackground(UiTheme.SURFACE);
    input.setCaretColor(UiTheme.SECONDARY);
    input.setLineWrap(true);
    input.setWrapStyleWord(true);
    input.setBorder(new RoundedBorder(
        UiTheme.INPUT_PADDING_X,
        UiTheme.INPUT_PADDING_Y));
    label.setLabelFor(input);

    input.getDocument().addDocumentListener(new DocumentListener() {
      @Override
      public void insertUpdate(DocumentEvent event) {
        updateDraft();
      }

      @Override
      public void removeUpdate(DocumentEvent event) {
        updateDraft();
      }

      @Override
      public void changedUpdate(DocumentEvent event) {
        updateDraft();
      }

      private void updateDraft() {
        draft.updateStep(index, input.getText());
        changeListener.run();
      }
    });

    textFields.add(input);
    addButtons.add(addButton);
    deleteButtons.add(deleteButton);

    row.add(header, BorderLayout.NORTH);
    row.add(input, BorderLayout.CENTER);
    return row;
  }

  private void updateEnabledState() {
    undoButton.setEnabled(editingEnabled && history.canUndo());

    for (JTextArea input : textFields) {
      input.setEnabled(editingEnabled);
    }
    for (JButton button : addButtons) {
      button.setEnabled(editingEnabled);
    }
    for (JButton button : deleteButtons) {
      button.setEnabled(editingEnabled && draft.size() > 1);
    }
  }
}