package interface_adapter.add_recipe.instructions;

import java.util.Objects;

/**
 * Deletes an instruction step and retains its text for undo.
 */
public final class DeleteInstructionCommand implements InstructionCommand {

  private final InstructionDraft draft;
  private final int index;
  private String deletedText;
  private boolean executed;

  /**
   * Creates a command that deletes a step.
   *
   * @param draft the draft to modify
   * @param index the zero-based index of the step to delete
   */
  public DeleteInstructionCommand(InstructionDraft draft, int index) {
    this.draft = Objects.requireNonNull(draft);
    this.index = index;
  }

  @Override
  public void execute() {
    if (executed) {
      throw new IllegalStateException(
          "This command has already been executed.");
    }

    deletedText = draft.removeStep(index);
    executed = true;
  }

  @Override
  public void undo() {
    if (!executed) {
      throw new IllegalStateException(
          "Execute the command before undoing it.");
    }

    draft.insertStep(index, deletedText);
    executed = false;
  }
}