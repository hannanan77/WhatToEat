package view.recipe_library;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Display-only split of one ingredient line into quantity, unit, name, and note.
 * The stored recipe is not changed. Text that cannot be parsed stays in the name.
 */
final class IngredientLine {

    private static final Pattern TRAILING_NOTE = Pattern.compile("^(.*\\S)\\s*\\(([^)]*)\\)\\s*$");
    private static final Pattern QUANTITY = Pattern.compile(
            "^(?<qty>\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+(?:\\.\\d+)?(?:\\s*[-\\u2013]\\s*\\d+(?:\\.\\d+)?)?)"
                    + "\\s+(?<rest>\\S.*)$");
    private static final Pattern ATTACHED = Pattern.compile(
            "^(?<qty>\\d+(?:\\.\\d+)?)(?<unit>[A-Za-z]+)\\s+(?<name>\\S.*)$");
    private static final String[] PHRASES = {"fluid ounces", "fluid ounce", "fl oz"};
    private static final Set<String> UNITS = Set.of(
            "g", "gram", "grams", "kg", "mg", "ml", "l", "litre", "liter", "litres", "liters",
            "oz", "ounce", "ounces", "lb", "lbs", "pound", "pounds", "cup", "cups",
            "tbsp", "tablespoon", "tablespoons", "tsp", "teaspoon", "teaspoons", "tbs",
            "piece", "pieces", "pinch", "pinches", "clove", "cloves", "can", "cans",
            "slice", "slices", "handful", "handfuls", "splash", "bunch", "bunches",
            "sprig", "sprigs", "pint", "pints", "quart", "quarts", "gallon", "gallons",
            "stick", "sticks", "head", "heads", "stalk", "stalks", "dash", "dashes",
            "drop", "drops", "tin", "tins", "jar", "jars", "packet", "packets",
            "package", "packages", "large", "small", "medium", "whole", "unspecified");

    private final String quantity;
    private final String unit;
    private final String name;
    private final String note;

    private IngredientLine(String quantity, String unit, String name, String note) {
        this.quantity = quantity;
        this.unit = unit;
        this.name = name;
        this.note = note;
    }

    static IngredientLine parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new IngredientLine(null, null, "", null);
        }
        String text = raw.trim().replaceAll("\\s+", " ");
        String note = null;
        Matcher noted = TRAILING_NOTE.matcher(text);
        if (noted.matches() && !noted.group(2).isBlank()) {
            note = noted.group(2).trim();
            text = noted.group(1).trim();
        }
        text = stripLeadingUnspecified(text);
        if (text.isEmpty()) {
            return new IngredientLine(null, null, raw.trim(), null);
        }

        Matcher quantity = QUANTITY.matcher(text);
        if (quantity.matches()) {
            return fromQuantity(quantity.group("qty"), quantity.group("rest"), note, raw.trim());
        }
        Matcher attached = ATTACHED.matcher(text);
        if (attached.matches() && UNITS.contains(attached.group("unit").toLowerCase(Locale.ROOT))
                && !attached.group("unit").equalsIgnoreCase("unspecified")) {
            return new IngredientLine(attached.group("qty"), attached.group("unit"),
                    attached.group("name").trim(), note);
        }
        return new IngredientLine(null, null, text, note);
    }

    private static IngredientLine fromQuantity(String quantity, String rest, String note, String raw) {
        String unit = matchingUnit(rest);
        String name = rest;
        if (unit != null && unit.equalsIgnoreCase("unspecified")) {
            name = rest.substring(unit.length()).trim();
            unit = null;
        }
        else if (unit != null) {
            name = rest.substring(unit.length()).trim();
            if (name.isEmpty()) {
                name = unit;
                unit = null;
            }
        }
        if (name.isEmpty()) {
            return new IngredientLine(null, null, raw, note);
        }
        return new IngredientLine(quantity.trim(), unit, name, note);
    }

    private static String stripLeadingUnspecified(String text) {
        if (text.equalsIgnoreCase("unspecified")) {
            return "";
        }
        if (text.toLowerCase(Locale.ROOT).startsWith("unspecified ")) {
            return text.substring("unspecified".length()).trim();
        }
        return text;
    }

    private static String matchingUnit(String rest) {
        String lower = rest.toLowerCase(Locale.ROOT);
        for (String phrase : PHRASES) {
            if (lower.equals(phrase) || lower.startsWith(phrase + " ")) {
                return rest.substring(0, phrase.length());
            }
        }
        int space = rest.indexOf(' ');
        String first = space < 0 ? rest : rest.substring(0, space);
        if (UNITS.contains(first.toLowerCase(Locale.ROOT))) {
            return first;
        }
        return null;
    }

    String quantity() {
        return quantity;
    }

    String unit() {
        return unit;
    }

    String name() {
        return name;
    }

    String note() {
        return note;
    }

    boolean blank() {
        return name == null || name.isBlank();
    }

    /** Quantity and unit on one tag. Missing units stay blank, never "unspecified". */
    String amount() {
        if (quantity == null || quantity.isBlank()) {
            return null;
        }
        if (unit == null || unit.isBlank() || unit.equalsIgnoreCase("unspecified")) {
            return displayNumber(quantity);
        }
        return displayNumber(quantity) + " " + unit;
    }

    private static String displayNumber(String quantity) {
        return quantity
                .replace("1/2", "\u00bd")
                .replace("1/4", "\u00bc")
                .replace("3/4", "\u00be")
                .replace("1/3", "\u2153")
                .replace("2/3", "\u2154");
    }
}
