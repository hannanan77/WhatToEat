package data_access.recipe_library;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import entity.Ingredient;

/**
 * Converts a TheMealDB measure string into a quantity and a unit.
 * Quantities that cannot be parsed stay unknown instead of being invented.
 */
public final class IngredientMeasureParser {

    private static final Pattern MIXED_NUMBER = Pattern.compile(
            "^(\\d+)(?:\\s+|\\s*[-–]\\s*)(\\d+)\\s*/\\s*(\\d+)\\s*(.*)$");
    private static final Pattern FRACTION = Pattern.compile(
            "^(\\d+)\\s*/\\s*(\\d+)\\s*(.*)$");
    private static final Pattern DECIMAL = Pattern.compile(
            "^(\\d+(?:\\.\\d+)?)\\s*(.*)$");
    private static final Pattern ALTERNATE_UNIT = Pattern.compile(
            "^([A-Za-z]+)\\s*/\\s*(?:\\d+\\s+\\d+\\s*/\\s*\\d+"
                    + "|\\d+\\s*/\\s*\\d+|\\d+(?:\\.\\d+)?)"
                    + "\\s*[A-Za-z]+(?:\\s+(.*))?$");

    private IngredientMeasureParser() {
    }

    public static final class ParsedMeasure {
        private final Double quantity;
        private final String unit;
        private final String description;
        private final String originalText;

        ParsedMeasure(Double quantity, String unit, String description,
                      String originalText) {
            this.quantity = quantity;
            this.unit = unit;
            this.description = description;
            this.originalText = originalText;
        }

        public Double getQuantity() {
            return quantity;
        }

        public String getUnit() {
            return unit;
        }

        public String getDescription() {
            return description;
        }

        public String getOriginalText() {
            return originalText;
        }
    }

    public static ParsedMeasure parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ParsedMeasure(null, "unspecified", null, raw);
        }

        String text = raw.trim()
                .replace('\u00a0', ' ')
                .replace("½", " 1/2")
                .replace("¼", " 1/4")
                .replace("¾", " 3/4")
                .replaceAll("\\s+", " ")
                .trim();

        Matcher mixed = MIXED_NUMBER.matcher(text);
        if (mixed.matches() && !mixed.group(3).equals("0")) {
            double value = Double.parseDouble(mixed.group(1))
                    + Double.parseDouble(mixed.group(2)) / Double.parseDouble(mixed.group(3));
            return parsedMeasure(value, mixed.group(4), raw);
        }

        Matcher fraction = FRACTION.matcher(text);
        if (fraction.matches() && !fraction.group(2).equals("0")) {
            double value = Double.parseDouble(fraction.group(1))
                    / Double.parseDouble(fraction.group(2));
            return parsedMeasure(value, fraction.group(3), raw);
        }

        Matcher decimal = DECIMAL.matcher(text);
        if (decimal.matches()) {
            return parsedMeasure(Double.parseDouble(decimal.group(1)),
                    decimal.group(2), raw);
        }

        if ("pinch".equalsIgnoreCase(text)) {
            return new ParsedMeasure(null, "a pinch", null, raw);
        }
        return new ParsedMeasure(null, text, null, raw);
    }

    private static ParsedMeasure parsedMeasure(Double quantity, String remainder,
                                               String originalText) {
        if (remainder == null || remainder.isBlank()) {
            return new ParsedMeasure(quantity, "pc", null, originalText);
        }

        final String cleanedRemainder = remainder.trim();
        final Matcher alternate = ALTERNATE_UNIT.matcher(cleanedRemainder);
        final boolean hasAlternate = alternate.matches();
        final String token = hasAlternate ? alternate.group(1) : Ingredient.leadingUnitToken(cleanedRemainder);
        if (token.isEmpty() || (!hasAlternate && token.length() < cleanedRemainder.length()
                && !Character.isWhitespace(cleanedRemainder.charAt(token.length())))) {
            return new ParsedMeasure(quantity, cleanedRemainder, null, originalText);
        }

        final String unitToken = token.toLowerCase(Locale.ROOT);
        if (Ingredient.isCountDescriptor(unitToken)) {
            return new ParsedMeasure(quantity, "pc",
                    cleanedRemainder, originalText);
        }
        final String recognizedUnit = Ingredient.normalizeUnitToken(unitToken);
        final String normalizedUnit = recognizedUnit == null
                ? unitToken : recognizedUnit;
        final String description = cleanDescription(
                hasAlternate ? alternate.group(2) : cleanedRemainder.substring(token.length()));
        return new ParsedMeasure(quantity, normalizedUnit, description, originalText);
    }

    private static String cleanDescription(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        return description.trim();
    }
}
