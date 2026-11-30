package view.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import view.UiTheme;

class EditorialThemeTest {

    @Test
    void recipeColorsStayOnTheSharedTheme() {
        assertEquals(UiTheme.BACKGROUND, EditorialTheme.BACKGROUND);
        assertEquals(UiTheme.SURFACE, EditorialTheme.CARD);
        assertEquals(UiTheme.MINT, EditorialTheme.CARD_HOVER);
        assertEquals(UiTheme.BUTTON_SECONDARY_HOVER, EditorialTheme.CARD_SELECTED);
        assertEquals(UiTheme.BUTTON_SECONDARY_PRESSED, EditorialTheme.CARD_SELECTED_HOVER);
        assertEquals(UiTheme.MINT, EditorialTheme.IMAGE_WELL);
        assertEquals(UiTheme.TEXT_PRIMARY, EditorialTheme.TEXT);
        assertEquals(UiTheme.TEXT_SECONDARY, EditorialTheme.MUTED);
        assertEquals(UiTheme.CARD_RADIUS * 2, EditorialTheme.CORNER_ARC);
    }
}
