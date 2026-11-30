package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class IngredientLineTest {

    @Test
    void splitsQuantityUnitAndName() {
        IngredientLine salmon = IngredientLine.parse("400 g Salmon");
        assertEquals("400", salmon.quantity());
        assertEquals("g", salmon.unit());
        assertEquals("Salmon", salmon.name());
        assertNull(salmon.note());

        IngredientLine oil = IngredientLine.parse("2 tablespoons Olive Oil");
        assertEquals("2", oil.quantity());
        assertEquals("tablespoons", oil.unit());
        assertEquals("Olive Oil", oil.name());
    }

    @Test
    void keepsFractionsRangesAndCompoundUnits() {
        IngredientLine half = IngredientLine.parse("1/2 cup Sugar");
        assertEquals("1/2", half.quantity());
        assertEquals("cup", half.unit());
        assertEquals("Sugar", half.name());

        IngredientLine mixed = IngredientLine.parse("1 1/2 tbsp Butter");
        assertEquals("1 1/2", mixed.quantity());
        assertEquals("tbsp", mixed.unit());
        assertEquals("Butter", mixed.name());

        IngredientLine range = IngredientLine.parse("2-3 cups Flour");
        assertEquals("2-3", range.quantity());
        assertEquals("cups", range.unit());
        assertEquals("Flour", range.name());

        IngredientLine fluid = IngredientLine.parse("2 fl oz Milk");
        assertEquals("2", fluid.quantity());
        assertEquals("fl oz", fluid.unit());
        assertEquals("Milk", fluid.name());

        IngredientLine attached = IngredientLine.parse("400g Salmon");
        assertEquals("400", attached.quantity());
        assertEquals("g", attached.unit());
        assertEquals("Salmon", attached.name());
    }

    @Test
    void hidesUnspecifiedAndDoesNotInventAQuantity() {
        IngredientLine cucumber = IngredientLine.parse("1 unspecified Cucumber");
        assertEquals("1", cucumber.quantity());
        assertNull(cucumber.unit());
        assertEquals("Cucumber", cucumber.name());

        IngredientLine herbs = IngredientLine.parse("Mixed herbs");
        assertNull(herbs.quantity());
        assertNull(herbs.unit());
        assertEquals("Mixed herbs", herbs.name());

        IngredientLine eggs = IngredientLine.parse("3 Eggs");
        assertEquals("3", eggs.quantity());
        assertNull(eggs.unit());
        assertEquals("Eggs", eggs.name());
    }

    @Test
    void keepsATrailingNoteWithoutDroppingTheName() {
        IngredientLine lime = IngredientLine.parse("Lime (zest and juice of 1)");
        assertNull(lime.quantity());
        assertEquals("Lime", lime.name());
        assertEquals("zest and juice of 1", lime.note());

        IngredientLine sifted = IngredientLine.parse("2 cups Flour (sifted)");
        assertEquals("2", sifted.quantity());
        assertEquals("cups", sifted.unit());
        assertEquals("Flour", sifted.name());
        assertEquals("sifted", sifted.note());
    }
}
