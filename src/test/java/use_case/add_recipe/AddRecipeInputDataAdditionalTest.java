package use_case.add_recipe;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AddRecipeInputDataTest {

  @Test
  void preservesNullIngredients() {
    AddRecipeInputData input = new AddRecipeInputData(
        "Soup", null, List.of("Cook."), null, 2);

    assertNull(input.getIngredients());
    assertEquals(List.of("Cook."), input.getInstructions());
  }

  @Test
  void preservesNullInstructions() {
    AddRecipeInputData.IngredientInputData ingredient =
        new AddRecipeInputData.IngredientInputData(
            "Tomato", 2.0, "piece");

    AddRecipeInputData input = new AddRecipeInputData(
        "Soup", List.of(ingredient), null, null, 2);

    assertNull(input.getInstructions());
    assertEquals(List.of(ingredient), input.getIngredients());
  }

  @Test
  void storesSubmittedValues() {
    AddRecipeInputData.IngredientInputData ingredient =
        new AddRecipeInputData.IngredientInputData(
            "Tomato", 2.0, "piece");

    AddRecipeInputData input = new AddRecipeInputData(
        "Tomato soup",
        List.of(ingredient),
        List.of("Chop.", "Cook."),
        "file:/recipe.png",
        2);

    assertEquals("Tomato soup", input.getName());
    assertEquals(List.of(ingredient), input.getIngredients());
    assertEquals(List.of("Chop.", "Cook."), input.getInstructions());
    assertEquals("file:/recipe.png", input.getImageUrl());
    assertEquals(Integer.valueOf(2), input.getServings());

    assertEquals("Tomato", ingredient.getName());
    assertEquals(Double.valueOf(2.0), ingredient.getQuantity());
    assertEquals("piece", ingredient.getUnit());
  }

  @Test
  void copiesListsSoOriginalChangesDoNotAffectInput() {
    AddRecipeInputData.IngredientInputData ingredient =
        new AddRecipeInputData.IngredientInputData(
            "Tomato", 2.0, "piece");

    List<AddRecipeInputData.IngredientInputData> ingredients =
        new ArrayList<>(List.of(ingredient));
    List<String> instructions =
        new ArrayList<>(List.of("Cook."));

    AddRecipeInputData input = new AddRecipeInputData(
        "Soup", ingredients, instructions, null, 2);

    ingredients.clear();
    instructions.clear();

    assertEquals(List.of(ingredient), input.getIngredients());
    assertEquals(List.of("Cook."), input.getInstructions());
  }

  @Test
  void returnedListsCannotBeModified() {
    AddRecipeInputData.IngredientInputData ingredient =
        new AddRecipeInputData.IngredientInputData(
            "Tomato", 2.0, "piece");

    AddRecipeInputData input = new AddRecipeInputData(
        "Soup",
        List.of(ingredient),
        List.of("Cook."),
        null,
        2);

    assertThrows(UnsupportedOperationException.class,
        () -> input.getIngredients().clear());

    assertThrows(UnsupportedOperationException.class,
        () -> input.getInstructions().clear());
  }

  @Test
  void preservesUnknownQuantity() {
    AddRecipeInputData.IngredientInputData ingredient =
        new AddRecipeInputData.IngredientInputData(
            "Salt", null, "unspecified");

    assertEquals("Salt", ingredient.getName());
    assertNull(ingredient.getQuantity());
    assertEquals("unspecified", ingredient.getUnit());
  }
}