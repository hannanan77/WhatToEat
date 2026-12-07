package interface_adapter.add_recipe.instructions;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Stores the ordered instruction steps currently being edited.
 * A draft always contains at least one step.
 */
public final class InstructionDraft {

  private final List<String> steps = new ArrayList<>();

  /**
   * Creates a draft containing one empty step.
   */
  public InstructionDraft() {
    steps.add("");
  }

  /**
   * Returns an immutable snapshot of the current steps.
   *
   * @return the steps in their current order
   */
  public List<String> getSteps() {
    return List.copyOf(steps);
  }

  /**
   * Returns the number of steps.
   *
   * @return the step count
   */
  public int size() {
    return steps.size();
  }

  /**
   * Returns the text at a zero-based index.
   *
   * @param index the step index
   * @return the step text
   */
  public String getStep(int index) {
    return steps.get(index);
  }

  void insertStep(int index, String text) {
    steps.add(index, Objects.requireNonNull(text));
  }

  String removeStep(int index) {
    if (steps.size() == 1) {
      throw new IllegalStateException(
          "At least one instruction step must remain.");
    }
    return steps.remove(index);
  }

  /**
   * Updates step text without adding an undo operation.
   *
   * @param index the step index
   * @param text  the new text
   */
  public void updateStep(int index, String text) {
    steps.set(index, Objects.requireNonNull(text));
  }
}