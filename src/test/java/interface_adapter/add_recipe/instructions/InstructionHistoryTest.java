package interface_adapter.add_recipe.instructions;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstructionHistoryTest {

  @Test
  void undoDeletionPreservesEditsToRemainingStep() {
    InstructionDraft draft = new InstructionDraft();
    InstructionHistory history = new InstructionHistory();

    draft.updateStep(0, "Wash rice.");
    history.execute(new AddInstructionCommand(draft, 1));
    draft.updateStep(1, "Cook rice.");

    history.execute(new DeleteInstructionCommand(draft, 0));
    draft.updateStep(0, "Cook rice slowly.");

    history.undo();

    assertEquals(
        List.of("Wash rice.", "Cook rice slowly."),
        draft.getSteps());
  }

  @Test
  void addAndDeleteAreUndoneInReverseOrder() {
    InstructionDraft draft = new InstructionDraft();
    InstructionHistory history = new InstructionHistory();

    draft.updateStep(0, "Wash rice.");
    history.execute(new AddInstructionCommand(draft, 1));
    draft.updateStep(1, "Cook rice.");
    history.execute(new DeleteInstructionCommand(draft, 0));

    assertEquals(List.of("Cook rice."), draft.getSteps());

    // Undo deletion restores the original text and position.
    history.undo();
    assertEquals(
        List.of("Wash rice.", "Cook rice."),
        draft.getSteps());

    // Undo addition removes the added step, including its text.
    history.undo();
    assertEquals(List.of("Wash rice."), draft.getSteps());
    assertFalse(history.canUndo());
  }

  @Test
  void failedCommandDoesNotReplacePreviousHistory() {
    InstructionDraft draft = new InstructionDraft();
    InstructionHistory history = new InstructionHistory();

    draft.updateStep(0, "Wash rice.");
    history.execute(new AddInstructionCommand(draft, 1));
    draft.updateStep(1, "Cook rice.");
    history.execute(new DeleteInstructionCommand(draft, 0));

    // Deleting the only remaining step must fail.
    assertThrows(
        IllegalStateException.class,
        () -> history.execute(
            new DeleteInstructionCommand(draft, 0)));

    assertTrue(history.canUndo());

    // Undo still reverses the last successful deletion.
    history.undo();
    assertEquals(
        List.of("Wash rice.", "Cook rice."),
        draft.getSteps());
  }

  @Test
  void editingTextDoesNotCreateUndoHistory() {
    InstructionDraft draft = new InstructionDraft();
    InstructionHistory history = new InstructionHistory();

    draft.updateStep(0, "Cook rice.");
    history.undo();

    assertEquals(List.of("Cook rice."), draft.getSteps());
    assertFalse(history.canUndo());
  }

  @Test
  void clearRemovesHistoryWithoutChangingDraft() {
    InstructionDraft draft = new InstructionDraft();
    InstructionHistory history = new InstructionHistory();

    draft.updateStep(0, "Wash rice.");
    history.execute(new AddInstructionCommand(draft, 1));
    draft.updateStep(1, "Cook rice.");

    history.clear();
    history.undo();

    assertEquals(
        List.of("Wash rice.", "Cook rice."),
        draft.getSteps());
    assertFalse(history.canUndo());
  }
}