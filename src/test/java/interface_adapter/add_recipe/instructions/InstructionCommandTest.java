package interface_adapter.add_recipe.instructions;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InstructionCommandTest {

  @Test
  void addInsertsAfterExistingStepAndUndoRestoresDraft() {
    InstructionDraft draft = new InstructionDraft();
    draft.updateStep(0, "Wash the rice.");

    InstructionCommand command = new AddInstructionCommand(draft, 1);
    command.execute();

    assertEquals(List.of("Wash the rice.", ""), draft.getSteps());

    command.undo();

    assertEquals(List.of("Wash the rice."), draft.getSteps());
  }

  @Test
  void deleteUndoRestoresTextAtOriginalPosition() {
    InstructionDraft draft = new InstructionDraft();
    draft.updateStep(0, "Wash the rice.");
    draft.insertStep(1, "Chop the tomatoes.");
    draft.insertStep(2, "Cook together.");

    InstructionCommand command =
        new DeleteInstructionCommand(draft, 1);
    command.execute();

    assertEquals(
        List.of("Wash the rice.", "Cook together."),
        draft.getSteps());

    command.undo();

    assertEquals(
        List.of(
            "Wash the rice.",
            "Chop the tomatoes.",
            "Cook together."),
        draft.getSteps());
  }

  @Test
  void cannotDeleteTheOnlyRemainingStep() {
    InstructionDraft draft = new InstructionDraft();
    draft.updateStep(0, "Cook the rice.");

    InstructionCommand command =
        new DeleteInstructionCommand(draft, 0);

    assertThrows(IllegalStateException.class, command::execute);
    assertEquals(List.of("Cook the rice."), draft.getSteps());
  }
}