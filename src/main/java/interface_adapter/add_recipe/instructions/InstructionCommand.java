package interface_adapter.add_recipe.instructions;

/**
 * An instruction-editing operation that can be executed and undone.
 */
public interface InstructionCommand {

  /**
   * Applies the operation.
   */
  void execute();

  /**
   * Reverses the operation after successful execution.
   */
  void undo();
}