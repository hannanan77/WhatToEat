package data_access.nutrition;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import entity.Ingredient;
import use_case.view_nutrition.IngredientNutritionData;

import static data_access.nutrition.FoodTextNormalizer.identityKey;
import static data_access.nutrition.FoodTextNormalizer.normalizeMeasure;

/** Reads and queries the immutable local nutrition and weight references. */
final class IngredientReferenceStore {

    /** Number of columns in each reference row. */
    private static final int TSV_COLUMN_COUNT = 3;
    /** Reference column for category-average density. */
    private static final String DENSITY_UNIT = "density_g_per_ml";
    /** Required nutrient columns for published reference nutrition. */
    private static final Set<String> NUTRIENT_KEYS = Set.of(
            "kcal_per_100g", "protein_per_100g",
            "carbs_per_100g", "fat_per_100g");
    /** A reference with this column is suitable for seasoning lookups. */
    private static final String SEASONING_KEY = "seasoning";
    /** Bundled tab-separated references on the application classpath. */
    private static final String REFERENCE_RESOURCE =
            "/ingredient-weight-references.tsv";

    /** Immutable reference rows keyed by food or recipe reference ID. */
    private final Map<String, Map<String, Double>> references;

    private IngredientReferenceStore(
            final Map<String, Map<String, Double>> values) {
        this.references = values;
    }

    static IngredientReferenceStore loadResource() {
        return load(IngredientReferenceStore.class
                .getResourceAsStream(REFERENCE_RESOURCE));
    }

    static IngredientReferenceStore load(final InputStream input) {
        if (input == null) {
            throw new IllegalStateException(
                    "Ingredient weight reference resource is missing.");
        }
        final Map<String, Map<String, Double>> references =
                new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            if (!"food\tmeasure\tvalue".equals(reader.readLine())) {
                throw new IOException(
                        "Invalid ingredient weight reference header.");
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                final String[] fields = line.split("\t", -1);
                if (fields.length != TSV_COLUMN_COUNT) {
                    throw new IOException(
                            "Invalid ingredient weight reference row.");
                }
                final double value = Double.parseDouble(fields[2]);
                if (!Double.isFinite(value) || value < 0.0
                        || (value == 0.0
                        && !NUTRIENT_KEYS.contains(fields[1]))) {
                    throw new IOException(
                            "Invalid ingredient weight reference value.");
                }
                references.computeIfAbsent(normalizeMeasure(fields[0]),
                                ignored -> new LinkedHashMap<>())
                        .put(fields[1], value);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(
                    "Could not load ingredient weight references.", exception);
        }
        final Map<String, Map<String, Double>> immutable =
                new LinkedHashMap<>();
        references.forEach((food, weights) ->
                immutable.put(food, Map.copyOf(weights)));
        return new IngredientReferenceStore(Map.copyOf(immutable));
    }

    Map<String, Double> weights(final String foodName) {
        final Map<String, Double> exact =
                references.get(normalizeMeasure(foodName));
        return exact == null
                ? references.getOrDefault(
                identityKey(foodName), Map.of())
                : exact;
    }

    Optional<IngredientNutritionData> nutrition(
            final String foodName, final boolean seasoningOnly) {
        final Map<String, Double> values = weights(foodName);
        final boolean seasoning = values.containsKey(SEASONING_KEY);
        if (!values.keySet().containsAll(NUTRIENT_KEYS)
                || (seasoningOnly && !seasoning)) {
            return Optional.empty();
        }
        final Map<String, Double> portions = new LinkedHashMap<>(values);
        portions.keySet().removeAll(NUTRIENT_KEYS);
        portions.remove(SEASONING_KEY);
        final Double density = portions.remove(DENSITY_UNIT);
        return Optional.of(new IngredientNutritionData(
                values.get("kcal_per_100g"), values.get("protein_per_100g"),
                values.get("carbs_per_100g"), values.get("fat_per_100g"), true,
                "Published reference nutrition for " + foodName + ".",
                portions, seasoning, density));
    }

    Double density(final String foodName) {
        return weights(foodName).get(DENSITY_UNIT);
    }

    Optional<Ingredient> recipePortion(
            final String recipeId, final Ingredient ingredient,
            final Integer knownServings) {
        final String unit = normalizeMeasure(ingredient.getNormalizedUnit());
        final boolean perServing = "to serve".equals(unit);
        final Number portions = perServing
                ? (Number) knownServings : ingredient.getQuantity();
        if (portions == null || (perServing && ingredient.hasKnownQuantity())) {
            return Optional.empty();
        }

        final String prefix = unit + "|";
        final String key = "recipe:" + recipeId + "|" + ingredient.getName();
        return weights(key).entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix))
                .findFirst()
                .flatMap(entry -> {
                    final double grams =
                            entry.getValue() * portions.doubleValue();
                    return Double.isFinite(grams) && grams > 0.0
                            ? Optional.of(new Ingredient(
                            entry.getKey().substring(prefix.length()),
                            grams, "g"))
                            : Optional.empty();
                });
    }
}
