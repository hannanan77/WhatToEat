package interface_adapter.add_recipe.instructions;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * Executes instruction commands and supports undo in reverse order.
 * Each editor should own its own history.
 */
public final class InstructionHistory {

  private final Deque<InstructionCommand> undoStack = new ArrayDeque<>();

  /**
   * Executes a command and records it only if execution succeeds.
   *
   * @param command a new command to execute
   */
  public void execute(InstructionCommand command) {
    Objects.requireNonNull(command).execute();
    undoStack.push(command);
  }

  /**
   * Indicates whether an operation can be undone.
   *
   * @return whether the history contains an executed command
   */
  public boolean canUndo() {
    return !undoStack.isEmpty();
  }

  /**
   * Undoes the most recent operation.
   * An empty history is a safe no-op.
   */
  public void undo() {
    if (undoStack.isEmpty()) {
      return;
    }

    InstructionCommand command = undoStack.peek();
    command.undo();
    undoStack.pop();
  }

  /**
   * Clears undo history without changing the draft.
   */
  public void clear() {
    undoStack.clear();
  }
}