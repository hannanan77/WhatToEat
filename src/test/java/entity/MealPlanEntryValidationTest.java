package entity;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MealPlanEntryValidationTest {

  private static final LocalDate DATE = LocalDate.of(2026, 11, 30);

  @ParameterizedTest
  @ValueSource(strings = {"Breakfast", "Lunch", "Dinner"})
  void acceptsAllSupportedMealTypes(String mealType) {
    MealPlanEntry entry = new MealPlanEntry(DATE, mealType, "recipe-1");

    assertEquals(DATE, entry.getDate());
    assertEquals(mealType, entry.getMealType());
    assertEquals("recipe-1", entry.getRecipeId());
  }

  @Test
  void trimsMealTypeAndRecipeId() {
    MealPlanEntry entry = new MealPlanEntry(
        DATE, "  Lunch  ", "  recipe-1  ");

    assertEquals("Lunch", entry.getMealType());
    assertEquals("recipe-1", entry.getRecipeId());
  }

  @Test
  void rejectsNullDate() {
    assertThrows(IllegalArgumentException.class,
        () -> new MealPlanEntry(null, "Breakfast", "recipe-1"));
  }

  @Test
  void rejectsNullMealType() {
    assertThrows(IllegalArgumentException.class,
        () -> new MealPlanEntry(DATE, null, "recipe-1"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "Snack", "breakfast"})
  void rejectsUnsupportedMealType(String mealType) {
    assertThrows(IllegalArgumentException.class,
        () -> new MealPlanEntry(DATE, mealType, "recipe-1"));
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   ", "\t", "\n"})
  void rejectsMissingOrBlankRecipeId(String recipeId) {
    assertThrows(IllegalArgumentException.class,
        () -> new MealPlanEntry(DATE, "Dinner", recipeId));
  }
}