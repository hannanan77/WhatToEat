package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class InstructionStepsTest {

    @Test
    void mergesStandaloneStepHeadingsIntoTheFollowingText() {
        assertEquals(List.of("Toss gently", "Season"),
                InstructionSteps.merge(List.of("STEP 1", "Toss gently", "Step 2", "Season")));
    }

    @Test
    void keepsTextThatSharesALineWithTheHeading() {
        assertEquals(List.of("Boil the water."),
                InstructionSteps.merge(List.of("STEP 1: Boil the water.")));
    }

    @Test
    void leavesOrdinaryStepsUntouched() {
        assertEquals(List.of("Simmer until soft", "Rest for 5 minutes."),
                InstructionSteps.merge(List.of("Simmer until soft", "Rest for 5 minutes.")));
    }

    @Test
    void keepsAParagraphThatMentionsAStep() {
        assertEquals(List.of("Repeat step 1 if the pan is dry."),
                InstructionSteps.merge(List.of("Repeat step 1 if the pan is dry.")));
    }

    @Test
    void highlightsOnlyAClearTimeOrTemperature() {
        assertEquals(List.of("10 minutes", "180°C"),
                InstructionSteps.highlights("Bake for 10 minutes at 180°C."));
        assertTrue(InstructionSteps.highlights("Toss gently").isEmpty());
    }
}
