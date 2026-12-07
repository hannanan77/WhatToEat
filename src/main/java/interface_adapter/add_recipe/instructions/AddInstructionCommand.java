package interface_adapter.add_recipe.instructions;

import java.util.Objects;

/**
 * Inserts an empty instruction step at a specified index.
 */
public final class AddInstructionCommand implements InstructionCommand {

  private final InstructionDraft draft;
  private final int index;
  private boolean executed;

  /**
   * Creates a command that inserts an empty step.
   *
   * @param draft the draft to modify
   * @param index the zero-based index for the new step
   */
  public AddInstructionCommand(InstructionDraft draft, int index) {
    this.draft = Objects.requireNonNull(draft);
    this.index = index;
  }

  @Override
  public void execute() {
    if (executed) {
      throw new IllegalStateException(
          "This command has already been executed.");
    }

    draft.insertStep(index, "");
    executed = true;
  }

  @Override
  public void undo() {
    if (!executed) {
      throw new IllegalStateException(
          "Execute the command before undoing it.");
    }

    draft.removeStep(index);
    executed = false;
  }
}