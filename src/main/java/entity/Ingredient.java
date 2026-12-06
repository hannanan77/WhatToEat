package entity;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Represents an ingredient used in a recipe.
 * Each ingredient has a name, a quantity, and a unit.
 * If the quantity is unknown, it is stored as null.
 */
public class Ingredient {

    private static final String FLUID_OUNCE = "fl\\.?\\s*oz\\.?|fluid\\s+ounces?";
    private static final Pattern LEADING_UNIT = Pattern.compile(
            "^(?:(?:" + FLUID_OUNCE + ")(?=\\s|$)|[a-z]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern FLUID_OUNCE_UNIT = Pattern.compile(
            FLUID_OUNCE, Pattern.CASE_INSENSITIVE);
    private static final Pattern SAVED_FRACTION_UNIT = Pattern.compile(
            "^[-–]\\s*(\\d+)\\s*/\\s*(\\d+)\\s*(.+)$");
    private static final Set<String> COUNT_DESCRIPTORS = Set.of(
            "beaten", "boneless", "chopped", "crushed", "diced", "drained", "extra",
            "finely", "grated", "halved", "large", "medium", "melted", "minced", "peeled",
            "quartered", "rinsed", "seeded", "shredded", "skinned", "skinless", "sliced",
            "small", "softened", "trimmed", "whole");

    private static final Set<String> PACKAGE_UNITS = Set.of(
            "packet", "pack", "package", "can", "jar", "bottle", "bag", "box",
            "pouch", "sachet", "tin", "carton", "tub", "tray");
    private static final Set<String> NAMED_PORTIONS = Set.of(
            "slice", "sprig", "stalk", "head", "bulb", "fillet",
            "bunch", "handful", "bundle", "stick", "wedge", "pod", "scoop");
    private static final Map<String, String> UNIT_ALIASES = Map.ofEntries(
            Map.entry("g", "g"),
            Map.entry("gram", "g"),
            Map.entry("kg", "kg"),
            Map.entry("kilogram", "kg"),
            Map.entry("mg", "mg"),
            Map.entry("milligram", "mg"),
            Map.entry("lb", "lb"),
            Map.entry("pound", "lb"),
            Map.entry("oz", "oz"),
            Map.entry("ounce", "oz"),
            Map.entry("ml", "ml"),
            Map.entry("milliliter", "ml"),
            Map.entry("millilitre", "ml"),
            Map.entry("l", "l"),
            Map.entry("liter", "l"),
            Map.entry("litre", "l"),
            Map.entry("tbsp", "tbsp"),
            Map.entry("tablespoon", "tbsp"),
            Map.entry("tblsp", "tbsp"),
            Map.entry("tbls", "tbsp"),
            Map.entry("tbs", "tbsp"),
            Map.entry("tsp", "tsp"),
            Map.entry("teaspoon", "tsp"),
            Map.entry("cup", "cup"),
            Map.entry("clove", "clove"),
            Map.entry("pc", "pc"),
            Map.entry("piece", "pc"),
            Map.entry("leaf", "pc"),
            Map.entry("leaves", "pc"),
            Map.entry("item", "pc"),
            Map.entry("small", "pc"),
            Map.entry("medium", "pc"),
            Map.entry("large", "pc"),
            Map.entry("pinch", "pinch"),
            Map.entry("pinches", "pinch"),
            Map.entry("dash", "dash"),
            Map.entry("dashes", "dash"),
            Map.entry("splash", "splash"),
            Map.entry("splashes", "splash")
    );

    // Conversion factors for supported weight units.
    // Each factor converts one unit into grams.
    private static final Map<String, Double> WEIGHT_CONVERSIONS = Map.of(
            "g", 1.0,
            "kg", 1000.0,
            "mg", 0.001,
            "lb", 453.59237,
            "oz", 28.349523125);

    // US household measures, USDA Food Buying Guide.
    private static final Map<String, Double> VOLUME_CONVERSIONS = Map.of(
            "tsp", 4.93, "tbsp", 14.79, "cup", 236.59, "fl oz", 29.5735295625,
            "ml", 1.0, "l", 1000.0);

    private final String name;
    private final Double quantity;
    private final String unit;

    /**
     * Creates an ingredient with the given information.
     * The name and unit cannot be null or blank.
     * A known quantity must be positive and finite.
     * A null quantity means the amount is unknown.
     * Invalid information causes an IllegalArgumentException.
     */
    public Ingredient(String name, Double quantity, String unit) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Ingredient name must not be null or blank.");
        }

        if (unit == null || unit.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Ingredient unit must not be null or blank.");
        }

        if (quantity != null
                && (!Double.isFinite(quantity) || quantity <= 0.0)) {
            throw new IllegalArgumentException(
                    "Known ingredient quantity must be positive and finite.");
        }

        this.name = name.trim();
        this.quantity = quantity;
        this.unit = unit.trim();
    }

    public String getName() {
        return name;
    }

    public Double getQuantity() {
        return quantity;
    }

    public String getUnit() {
        return unit;
    }

    /** Normalizes accent, case and spacing for ingredient lookups. */
    public static String foodNameKey(String foodName) {
        return Normalizer.normalize(foodName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").trim().toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    /** Returns the concise unit used for calculations and nutrition display. */
    public String getNormalizedUnit() {
        final String leadingToken = leadingUnitToken(unit);
        if (hasKnownQuantity() && isCountDescriptor(leadingToken)) {
            return "pc";
        }
        final String normalized = normalizeUnitToken(leadingToken);
        return normalized == null ? unit : normalized;
    }

    /** Returns the unit at the start of a measurement, before any preparation details. */
    public static String leadingUnitToken(String measurement) {
        final Matcher matcher = LEADING_UNIT.matcher(measurement);
        return matcher.find() ? matcher.group() : "";
    }

    /**
     * Checks whether the token describes a counted ingredient rather than a measurement unit.
     *
     * @param unitToken token to check, without regard to case
     * @return true if the token is a recognized count descriptor
     * @throws NullPointerException if the token is null
     */
    public static boolean isCountDescriptor(String unitToken) {
        return COUNT_DESCRIPTORS.contains(unitToken.toLowerCase(Locale.ROOT));
    }

    /** Restores a mixed fraction stored by the earlier import parser as two fields. */
    public Ingredient recoverSavedMixedMeasure() {
        final Matcher matcher = SAVED_FRACTION_UNIT.matcher(unit);
        if (!hasKnownQuantity() || !matcher.matches() || quantity != Math.floor(quantity)) {
            return this;
        }
        final double numerator = Double.parseDouble(matcher.group(1));
        final double denominator = Double.parseDouble(matcher.group(2));
        final String recoveredUnit = normalizeUnitToken(matcher.group(3));
        if (recoveredUnit == null || !Double.isFinite(denominator)
                || numerator <= 0 || numerator >= denominator) {
            return this;
        }
        return new Ingredient(name, quantity + numerator / denominator, recoveredUnit);
    }

    /** Returns the volume of one canonical unit, or null for a non-volume unit. */
    public static Double millilitresPerUnit(String unit) {
        return unit == null ? null : VOLUME_CONVERSIONS.get(unit);
    }

    /** Returns the canonical form of one recognized unit token. */
    public static String normalizeUnitToken(String unitToken) {
        if (unitToken == null || unitToken.isBlank()) {
            return null;
        }
        final String token = unitToken.trim().toLowerCase(Locale.ROOT);
        if (FLUID_OUNCE_UNIT.matcher(token).matches()) {
            return "fl oz";
        }
        final String singular = token.endsWith("s")
                ? token.substring(0, token.length() - 1) : token;
        final String direct = UNIT_ALIASES.get(token);
        if (direct != null) {
            return direct;
        }
        if (isPackageUnit(singular) || NAMED_PORTIONS.contains(singular)) {
            return singular;
        }
        final String singularAlias = UNIT_ALIASES.get(singular);
        if (singularAlias != null) {
            return singularAlias;
        }
        if (token.endsWith("es")) {
            final String withoutEs = token.substring(0, token.length() - 2);
            if (isPackageUnit(withoutEs) || NAMED_PORTIONS.contains(withoutEs)) {
                return withoutEs;
            }
        }
        return null;
    }

    /** Returns whether the canonical unit denotes a package. */
    public static boolean isPackageUnit(String unit) {
        return unit != null && PACKAGE_UNITS.contains(unit);
    }

    /** Returns whether the canonical unit denotes a countable portion. */
    public static boolean isCountUnit(String unit) {
        return unit != null && ("pc".equals(unit) || "clove".equals(unit)
                || NAMED_PORTIONS.contains(unit));
    }

    /**
     * Checks whether the ingredient has a known quantity.
     * Returns true if the quantity is known.
     * Returns false if the quantity is null.
     */
    public boolean hasKnownQuantity() {
        return quantity != null;
    }

    /**
     * Converts the ingredient's quantity into grams.
     * Supported units are g, kg, mg, lb, and oz.
     * Returns null if the quantity is unknown or
     * the unit cannot be directly converted into grams.
     * For example, 2 kg becomes 2000 g.
     */
    public Double getWeightInGrams() {
        if (!hasKnownQuantity()) {
            return null;
        }

        final Double factor = WEIGHT_CONVERSIONS.get(getNormalizedUnit());

        if (factor == null) {
            return null;
        }

        return quantity * factor;
    }
}
