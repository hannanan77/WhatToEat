package data_access.nutrition;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import entity.Ingredient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.view_nutrition.IngredientNutritionData;

import static data_access.nutrition.FoodTextNormalizer.identityKey;
import static data_access.nutrition.FoodTextNormalizer.normalizeMeasure;

/** Maps USDA JSON to match candidates, nutrients and portion weights. */
final class UsdaResponseParser {

    /** USDA energy, in kilocalories. */
    private static final int ENERGY = 1008;
    /** USDA energy calculated using general Atwater factors. */
    private static final int ENERGY_ATWATER_GENERAL = 2047;
    /** USDA energy calculated using food-specific Atwater factors. */
    private static final int ENERGY_ATWATER_SPECIFIC = 2048;
    /** USDA protein nutrient ID. */
    private static final int PROTEIN = 1003;
    /** USDA carbohydrate nutrient ID. */
    private static final int CARBOHYDRATES = 1005;
    /** USDA fat nutrient ID. */
    private static final int FAT = 1004;
    /** Gram differences greater than this make identical units ambiguous. */
    private static final double PORTION_WEIGHT_TOLERANCE = 0.001;
    /** Fluid-ounce label used for density conversion. */
    private static final Pattern FLUID_OUNCE =
            Pattern.compile("fl(?:uid)? (?:oz|ounces?)(?: |$).*");
    /** Labels that describe a whole, countable item. */
    private static final Set<String> WHOLE_PORTION_LABELS = Set.of(
            "pc", "item", "each", "fruit", "whole", "small", "medium",
            "large", "regular", "standard");
    /** Regex group for a decimal amount. */
    private static final int DECIMAL_AMOUNT_GROUP = 4;
    /** Regex group for the portion label following an amount. */
    private static final int PORTION_LABEL_GROUP = 5;
    /** An amount at the start of a portion label, including fractions. */
    private static final Pattern LEADING_PORTION_AMOUNT = Pattern.compile(
            "^(?:(?:(\\d+)\\s+)?(\\d+)\\s*/\\s*(\\d+)"
                    + "|(\\d+(?:\\.\\d+)?))(?:\\s+(.*)|$)");

    JSONArray searchResults(final String response) {
        return new JSONObject(response).getJSONArray("foods");
    }

    Map<String, Double> detailPortions(final String response) {
        final JSONObject food = new JSONObject(response);
        requireArrayIfPresent(food, "foodMeasures");
        requireArrayIfPresent(food, "foodPortions");
        return extractPortionWeights(food);
    }

    private void requireArrayIfPresent(
            final JSONObject food, final String field) {
        if (!food.isNull(field) && food.optJSONArray(field) == null) {
            throw new JSONException("Invalid USDA portion field: " + field);
        }
    }

    UsdaFoodMatcher.Candidate toCandidate(final JSONObject food) {
        return new UsdaFoodMatcher.Candidate(food.optString("description", ""),
                food.optString("dataType", ""),
                food.optString("foodCategory", ""));
    }

    boolean isBasicFood(final JSONObject food) {
        final String dataType = food.optString("dataType", "").trim();
        return dataType.isEmpty()
                || "Foundation".equalsIgnoreCase(dataType)
                || "SR Legacy".equalsIgnoreCase(dataType)
                || dataType.toLowerCase(Locale.ROOT).contains("survey");
    }

    Optional<IngredientNutritionData> parseFood(
            final JSONObject food, final boolean broaderEquivalent,
            final boolean completeOnly) {
        final JSONArray nutrients = food.optJSONArray("foodNutrients");
        if (nutrients == null) {
            return Optional.empty();
        }

        Double calories = null;
        int energyPriority = Integer.MAX_VALUE;
        Double protein = null;
        Double carbohydrates = null;
        Double fat = null;

        for (int index = 0; index < nutrients.length(); index++) {
            final JSONObject nutrient = nutrients.optJSONObject(index);
            if (nutrient == null || nutrient.isNull("value")) {
                continue;
            }

            final double value = nutrient.optDouble("value", Double.NaN);
            if (!Double.isFinite(value) || value < 0.0) {
                continue;
            }

            final int nutrientId = nutrient.optInt("nutrientId", -1);
            final String unit = nutrient.optString("unitName", "");
            final int candidatePriority = energyPriority(nutrientId);
            if (candidatePriority < energyPriority && isUnit(unit, "KCAL")) {
                calories = value;
                energyPriority = candidatePriority;
            } else if (nutrientId == PROTEIN && isUnit(unit, "G")) {
                protein = value;
            } else if (nutrientId == CARBOHYDRATES && isUnit(unit, "G")) {
                carbohydrates = value;
            } else if (nutrientId == FAT && isUnit(unit, "G")) {
                fat = value;
            }
        }

        if ((calories == null && protein == null
                && carbohydrates == null && fat == null)
                || ((completeOnly || "Foundation".equalsIgnoreCase(
                food.optString("dataType", "").trim()))
                && (calories == null || protein == null
                || carbohydrates == null || fat == null))) {
            return Optional.empty();
        }

        final JSONObject categoryObject = food.optJSONObject("foodCategory");
        final String category = categoryObject == null
                ? food.optString("foodCategory", "")
                : categoryObject.optString("description", "");
        return Optional.of(new IngredientNutritionData(
                calories, protein, carbohydrates, fat, broaderEquivalent,
                createSourceNote(food), extractPortionWeights(food),
                isSeasoningCategory(category), null));
    }

    private Map<String, Double> extractPortionWeights(final JSONObject food) {
        final String foodName = normalizeMeasure(
                food.optString("description", "").split(",", 2)[0]);
        final Map<String, Double> weights = new LinkedHashMap<>();
        final Map<String, Integer> priorities = new LinkedHashMap<>();
        final Set<String> ambiguousUnits = new HashSet<>();
        addPortions(food.optJSONArray("foodMeasures"), foodName, weights,
                priorities, ambiguousUnits);
        addPortions(food.optJSONArray("foodPortions"), foodName, weights,
                priorities, ambiguousUnits);
        return weights;
    }

    private void addPortions(
            final JSONArray portions, final String foodName,
            final Map<String, Double> weights,
            final Map<String, Integer> priorities,
            final Set<String> ambiguousUnits) {
        if (portions == null) {
            return;
        }
        for (int index = 0; index < portions.length(); index++) {
            final JSONObject portion = portions.optJSONObject(index);
            if (portion == null) {
                continue;
            }
            final double amount = portionAmount(portion);
            final double totalGrams =
                    portion.optDouble("gramWeight", Double.NaN);
            final PortionUnit portionUnit = portionUnit(portion, foodName);
            if (portionUnit == null || !Double.isFinite(totalGrams)
                    || totalGrams <= 0.0
                    || !Double.isFinite(amount) || amount <= 0.0) {
                continue;
            }
            final boolean fluidOunce = "fl oz".equals(portionUnit.unit);
            final String unit = fluidOunce ? "ml" : portionUnit.unit;
            final double grams = totalGrams / (fluidOunce
                    ? amount * Ingredient.millilitresPerUnit("fl oz") : amount);
            final Integer existingPriority = priorities.get(unit);
            if (existingPriority != null
                    && portionUnit.priority < existingPriority) {
                weights.put(unit, grams);
                priorities.put(unit, portionUnit.priority);
                ambiguousUnits.remove(unit);
                continue;
            }
            if (existingPriority != null
                    && portionUnit.priority > existingPriority) {
                continue;
            }
            if (ambiguousUnits.contains(unit)) {
                continue;
            }
            final Double existing = weights.get(unit);
            if (existing == null) {
                weights.put(unit, grams);
                priorities.put(unit, portionUnit.priority);
            } else if (Math.abs(existing - grams) > PORTION_WEIGHT_TOLERANCE) {
                weights.remove(unit);
                ambiguousUnits.add(unit);
            }
        }
    }

    private double portionAmount(final JSONObject portion) {
        if (portion.has("amount") && !portion.isNull("amount")) {
            return portion.optDouble("amount", Double.NaN);
        }
        final String text = portion.optString("disseminationText",
                portion.optString("portionDescription", "")).trim();
        final Matcher matcher = LEADING_PORTION_AMOUNT.matcher(text);
        if (!matcher.matches()) {
            return text.isEmpty() ? 1.0 : Double.NaN;
        }
        if (matcher.group(DECIMAL_AMOUNT_GROUP) != null) {
            return Double.parseDouble(matcher.group(DECIMAL_AMOUNT_GROUP));
        }
        final double whole = matcher.group(1) == null
                ? 0.0 : Double.parseDouble(matcher.group(1));
        final double denominator = Double.parseDouble(matcher.group(3));
        return denominator == 0.0 ? Double.NaN
                : whole + Double.parseDouble(matcher.group(2)) / denominator;
    }

    private PortionUnit portionUnit(
            final JSONObject portion, final String foodName) {
        final String label = portion.optString("disseminationText",
                portion.optString("portionDescription",
                        portion.optString("modifier", ""))).trim();
        final Matcher matcher = LEADING_PORTION_AMOUNT.matcher(label);
        final String serving = matcher.matches()
                && matcher.group(PORTION_LABEL_GROUP) != null
                ? normalizeMeasure(matcher.group(PORTION_LABEL_GROUP)
                .replaceAll("\\([^)]*\\)", ""))
                : "";
        final JSONObject measureUnit = portion.optJSONObject("measureUnit");
        final String structuredUnit = portion.optString("measureUnitName",
                measureUnit == null ? "" : measureUnit.optString("name", ""));
        final String portionLabel = serving.isEmpty()
                ? normalizeMeasure(label.replaceAll("\\([^)]*\\)", ""))
                : serving;
        if (FLUID_OUNCE.matcher(portionLabel).matches()
                || FLUID_OUNCE.matcher(
                normalizeMeasure(structuredUnit)).matches()) {
            // An explicit yield describes a different preparation.
            return portionLabel.contains("yields")
                    ? null : new PortionUnit("fl oz", 1);
        }
        final String packageLabel = portionLabel.replaceFirst(
                "^(small|medium|large|standard|regular|individual) ", "");
        final String packageUnit = Ingredient.normalizeUnitToken(
                structuredUnit.isBlank()
                        || "undetermined".equalsIgnoreCase(structuredUnit)
                        ? packageLabel.split(" ", 2)[0] : structuredUnit);
        if (Ingredient.isPackageUnit(packageUnit)) {
            if (portionLabel.matches("^(small|medium|large) .*")) {
                return null;
            }
            final boolean typical = portionLabel.startsWith("standard ")
                    || portionLabel.startsWith("regular ")
                    || portionLabel.contains("drained solids");
            return new PortionUnit(packageUnit, typical ? 0 : 1);
        }

        final StringBuilder text = new StringBuilder();
        appendPortionText(text, portion.optString("disseminationText", ""));
        appendPortionText(text, portion.optString("portionDescription", ""));
        appendPortionText(text, portion.optString("modifier", ""));
        appendPortionText(text, portion.optString("measureUnitName", ""));
        appendPortionText(text,
                portion.optString("measureUnitAbbreviation", ""));
        if (measureUnit != null) {
            appendPortionText(text, measureUnit.optString("name", ""));
            appendPortionText(text, measureUnit.optString("abbreviation", ""));
        }

        final String normalized = normalizeMeasure(text.toString()
                .replaceAll("\\([^)]*\\)", ""));
        for (String word : normalized.split("\\s+")) {
            final String unit = Ingredient.normalizeUnitToken(word);
            if (unit != null && !"pc".equals(unit)
                    && (Ingredient.isCountUnit(unit)
                    || Ingredient.millilitresPerUnit(unit) != null
                    || "pinch".equals(unit))) {
                return new PortionUnit(unit, 0);
            }
        }
        // Match a whole-food label, or an explicit standalone count or size.
        final String portionFood = portionLabel.replaceFirst(
                "^(regular|standard|whole|small|medium|large) ", "");
        if (WHOLE_PORTION_LABELS.contains(
                identityKey(portionFood))
                || (!foodName.isEmpty() && identityKey(foodName)
                .equals(identityKey(
                        portionFood.replaceFirst(" unpeeled$", ""))))
                || (portionLabel.isEmpty() && WHOLE_PORTION_LABELS.contains(
                identityKey(structuredUnit)))) {
            final int priority = portionLabel.matches(
                    "^(regular|standard|medium)( |$).*") ? 0
                    : portionLabel.matches("^(small|large)( |$).*") ? 2 : 1;
            return new PortionUnit("pc", priority);
        }
        return null;
    }

    private boolean isSeasoningCategory(final String foodCategory) {
        final String normalized = normalizeMeasure(foodCategory);
        return normalized.contains("spice") || normalized.contains("herb")
                || normalized.contains("seasoning");
    }

    private void appendPortionText(
            final StringBuilder target, final String value) {
        if (value != null && !value.isBlank()) {
            target.append(' ').append(value);
        }
    }

    private int energyPriority(final int nutrientId) {
        if (nutrientId == ENERGY_ATWATER_GENERAL) {
            return 0;
        }
        if (nutrientId == ENERGY_ATWATER_SPECIFIC) {
            return 1;
        }
        if (nutrientId == ENERGY) {
            return 2;
        }
        return Integer.MAX_VALUE;
    }

    private boolean isUnit(final String actual, final String expected) {
        return expected.equalsIgnoreCase(actual);
    }

    private String createSourceNote(final JSONObject food) {
        final String description =
                food.optString("description", "selected food").trim();
        final long fdcId = food.optLong("fdcId", -1L);
        final String identifier = fdcId < 0 ? "" : " (FDC ID " + fdcId + ")";
        return "USDA FoodData Central match: " + description + identifier + ".";
    }


    /** Canonical USDA portion unit and its preference for a typical piece. */
    private static final class PortionUnit {
        /** Canonical unit. */
        private final String unit;
        /** Lower numbers represent more typical portions. */
        private final int priority;

        PortionUnit(final String measure, final int preference) {
            this.unit = measure;
            this.priority = preference;
        }
    }
}
