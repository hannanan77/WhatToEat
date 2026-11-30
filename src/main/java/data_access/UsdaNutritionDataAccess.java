package data_access;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import entity.Ingredient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.NutritionDataAccessInterface;

/**
 * Retrieves per-100-gram nutrition values from USDA FoodData Central.
 * Selects the most suitable basic food match with supported nutrients.
 */
public class UsdaNutritionDataAccess implements NutritionDataAccessInterface {

    static final String SEARCH_URL =
            "https://api.nal.usda.gov/fdc/v1/foods/search";
    static final String FOOD_DETAILS_URL =
            "https://api.nal.usda.gov/fdc/v1/food/";

    private static final String DEFAULT_PROXY_URL =
            "https://whattoeat-usda.1467629578.workers.dev";

    private static final int ENERGY = 1008;
    private static final int ENERGY_ATWATER_GENERAL = 2047;
    private static final int ENERGY_ATWATER_SPECIFIC = 2048;
    private static final int PROTEIN = 1003;
    private static final int CARBOHYDRATES = 1005;
    private static final int FAT = 1004;

    private static final int CONNECT_TIMEOUT_MILLISECONDS = 8000;
    private static final int READ_TIMEOUT_MILLISECONDS = 8000;
    private static final int SEARCH_RESULT_LIMIT = 20;
    private static final String DENSITY_UNIT = "density_g_per_ml";
    private static final Set<String> NUTRIENT_KEYS = Set.of(
            "kcal_per_100g", "protein_per_100g", "carbs_per_100g", "fat_per_100g");
    private static final String SEASONING_KEY = "seasoning";
    private static final String REFERENCE_RESOURCE = "/ingredient-weight-references.tsv";
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(CONNECT_TIMEOUT_MILLISECONDS))
            .build();
    private static final List<String> SEARCH_DATA_TYPES = List.of(
            "Foundation", "SR Legacy", "Survey (FNDDS)");
    private static final Pattern FLUID_OUNCE = Pattern.compile("fl(?:uid)? (?:oz|ounces?)(?: |$).*");
    private static final Set<String> WHOLE_PORTION_LABELS = Set.of(
            "pc", "item", "each", "fruit", "whole", "small", "medium", "large", "regular", "standard");
    private static final Pattern LEADING_PORTION_AMOUNT = Pattern.compile(
            "^(?:(?:(\\d+)\\s+)?(\\d+)\\s*/\\s*(\\d+)"
                    + "|(\\d+(?:\\.\\d+)?))(?:\\s+(.*)|$)");
    private static final Map<String, Map<String, Double>> REFERENCES = loadReferences();
    private final String apiKey;
    private final String proxyUrl;
    private final SearchGateway httpGateway;
    private final DetailGateway detailGateway;
    private final UsdaFoodMatcher foodMatcher = new UsdaFoodMatcher();
    private final Map<String, Optional<IngredientNutritionData>> cache =
            new ConcurrentHashMap<>();
    private final Map<String, Optional<IngredientNutritionData>> portionCache =
            new ConcurrentHashMap<>();
    private final Map<String, Long> selectedFoodIds = new ConcurrentHashMap<>();
    private final Map<String, Long> equivalentPortionFoodIds = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, Double>> detailPortionCache = new ConcurrentHashMap<>();

    /** Uses the shared USDA proxy, with an optional URL override for development. */
    public UsdaNutritionDataAccess() {
        this(null, configuredProxyUrl(), UsdaNutritionDataAccess::post,
                UsdaNutritionDataAccess::get);
    }

    private static String configuredProxyUrl() {
        final String override = System.getenv("USDA_PROXY_URL");
        return override == null || override.isBlank() ? DEFAULT_PROXY_URL : override;
    }

    /** Constructor used by tests to supply deterministic API responses. */
    UsdaNutritionDataAccess(String apiKey, HttpGateway httpGateway) {
        this(apiKey, (url, requestBody) -> httpGateway.get(url), httpGateway::get);
    }

    /** Constructor used by request-format tests to inspect the POST body. */
    UsdaNutritionDataAccess(String apiKey, SearchGateway httpGateway) {
        this(apiKey, httpGateway, url -> {
            throw new IOException("Food details gateway is not configured.");
        });
    }

    /** Constructor used by portion tests to supply both API responses. */
    UsdaNutritionDataAccess(String apiKey, SearchGateway httpGateway,
                            DetailGateway detailGateway) {
        this(apiKey, null, httpGateway, detailGateway);
    }

    private UsdaNutritionDataAccess(String apiKey, String proxyUrl,
                                    SearchGateway httpGateway, DetailGateway detailGateway) {
        this.apiKey = apiKey == null || apiKey.isBlank() ? null : apiKey.trim();
        this.proxyUrl = proxyUrl == null || proxyUrl.isBlank()
                ? null : proxyUrl.trim().replaceFirst("/+$", "");
        this.httpGateway = httpGateway;
        this.detailGateway = detailGateway;
    }

    @Override
    public Optional<IngredientNutritionData> findNutrition(String ingredientName) {
        return findNutrition(ingredientName, false);
    }

    private Optional<IngredientNutritionData> findNutrition(
            String ingredientName, boolean seasoningOnly) {
        if (ingredientName == null || ingredientName.isBlank()) {
            return Optional.empty();
        }
        if (apiKey == null && proxyUrl == null) {
            throw new IllegalStateException(
                    "Set USDA_API_KEY or USDA_PROXY_URL before requesting nutrition data.");
        }

        final String normalizedName = Ingredient.foodNameKey(ingredientName);
        if (normalizedName.isEmpty()) {
            return Optional.empty();
        }
        return cache.computeIfAbsent(lookupKey(normalizedName, seasoningOnly),
                key -> loadNutrition(normalizedName, key, seasoningOnly));
    }

    @Override
    public Optional<IngredientNutritionData> findNutritionWithPortions(
            String ingredientName) {
        return findNutritionWithPortions(ingredientName, Set.of());
    }

    @Override
    public Optional<IngredientNutritionData> findNutritionWithPortions(
            String ingredientName, Set<String> requestedUnits) {
        return findNutritionWithPortions(ingredientName, requestedUnits, false);
    }

    @Override
    public Optional<IngredientNutritionData> findSeasoningWithPortions(
            String ingredientName, Set<String> requestedUnits) {
        return findNutritionWithPortions(ingredientName, requestedUnits, true);
    }

    private Optional<IngredientNutritionData> findNutritionWithPortions(
            String ingredientName, Set<String> requestedUnits, boolean seasoningOnly) {
        final Optional<IngredientNutritionData> nutrition =
                findNutrition(ingredientName, seasoningOnly);
        if (nutrition.isEmpty()) {
            return nutrition;
        }
        if (requestedUnits != null && !requestedUnits.isEmpty()
                && requestedUnits.stream().allMatch(unit -> nutrition.get()
                .getPortionWeightG(unit).isPresent())) {
            return nutrition;
        }
        final String key = lookupKey(Ingredient.foodNameKey(ingredientName), seasoningOnly);
        Optional<IngredientNutritionData> withPortions = nutrition;
        try {
            withPortions = portionCache.computeIfAbsent(key, ignored ->
                    Optional.of(addPortionWeights(nutrition.get(), selectedFoodIds.get(key), null)));
            final Long equivalent = equivalentPortionFoodIds.get(key);
            final IngredientNutritionData selected = withPortions.orElseThrow();
            if (equivalent != null && requestedUnits != null && requestedUnits.stream()
                    .anyMatch(unit -> selected.getPortionWeightG(unit).isEmpty())) {
                return Optional.of(addPortionWeights(selected, equivalent, requestedUnits));
            }
        }
        catch (UncheckedIOException exception) {
            // Keep verified portions already obtained. Details can be retried on the next lookup.
        }
        return withPortions;
    }

    private String lookupKey(String name, boolean seasoningOnly) {
        return seasoningOnly ? "\u0000" + name : name;
    }

    private Optional<IngredientNutritionData> loadNutrition(
            String ingredientName, String key, boolean seasoningOnly) {
        try {
            final JSONArray foods = searchFoods(ingredientName);
            final Map<String, Boolean> fallbacks = foodMatcher.fallbackNames(ingredientName);
            final Optional<IngredientNutritionData> reference =
                    referenceNutrition(ingredientName, seasoningOnly)
                            .or(() -> fallbacks.entrySet().stream()
                                    .filter(entry -> !entry.getValue())
                                    .flatMap(entry -> referenceNutrition(entry.getKey(), seasoningOnly)
                                            .stream())
                                    .findFirst());
            final boolean completeOnly = fallbacks.containsValue(true) || reference.isPresent();
            final Optional<IngredientNutritionData> match =
                    selectNutrition(foods, key, ingredientName, false, seasoningOnly, completeOnly);
            if (match.isPresent()) {
                return match;
            }
            for (Map.Entry<String, Boolean> fallback : fallbacks.entrySet()) {
                final Optional<IngredientNutritionData> local = selectNutrition(
                        foods, key, fallback.getKey(), fallback.getValue(), seasoningOnly, completeOnly);
                if (local.isPresent()) {
                    return local;
                }
            }
            for (Map.Entry<String, Boolean> fallback : fallbacks.entrySet()) {
                final Optional<IngredientNutritionData> result = selectNutrition(
                        searchFoods(fallback.getKey()), key,
                        fallback.getKey(), fallback.getValue(), seasoningOnly, completeOnly);
                if (result.isPresent()) {
                    return result;
                }
            }
            if (fallbacks.isEmpty() && reference.isEmpty()
                    && !foodMatcher.hasExplicitPreparation(ingredientName)) {
                return selectNutrition(searchFoods(ingredientName + " raw"),
                        key, ingredientName, false, seasoningOnly, false);
            }
            return reference.or(() -> completeOnly
                    ? selectNutrition(foods, key, ingredientName, false, seasoningOnly, false)
                    : Optional.empty());
        }
        catch (IOException exception) {
            throw new UncheckedIOException(
                    "USDA FoodData Central could not be reached.", exception);
        }
        catch (JSONException exception) {
            throw new IllegalStateException(
                    "USDA FoodData Central returned an invalid response.", exception);
        }
    }

    private JSONArray searchFoods(String name) throws IOException {
        return new JSONObject(httpGateway.post(createSearchUrl(), createSearchRequestBody(name)))
                .getJSONArray("foods");
    }

    private IngredientNutritionData addPortionWeights(IngredientNutritionData nutrition,
                                                      Long fdcId, Set<String> missingUnits) {
        if (fdcId == null) {
            return nutrition;
        }
        final Map<String, Double> documented =
                detailPortionCache.computeIfAbsent(fdcId, this::loadPortionWeights);
        final Map<String, Double> portions = new LinkedHashMap<>(nutrition.getPortionWeightsG());
        if (missingUnits == null) {
            portions.putAll(documented);
        }
        else {
            for (String unit : missingUnits) {
                if (documented.containsKey(unit)) {
                    portions.putIfAbsent(unit, documented.get(unit));
                }
            }
        }
        return new IngredientNutritionData(
                nutrition.getCaloriesKcalPer100g(),
                nutrition.getProteinGPer100g(),
                nutrition.getCarbohydratesGPer100g(),
                nutrition.getFatGPer100g(),
                nutrition.isEstimatedNutritionData(), nutrition.getNote(), portions,
                nutrition.isSeasoning(), nutrition.getCategoryDensityGPerMl());
    }

    private Map<String, Double> loadPortionWeights(long fdcId) {
        try {
            return extractPortionWeights(new JSONObject(
                    detailGateway.get(createFoodDetailsUrl(fdcId))));
        }
        catch (IOException exception) {
            throw new UncheckedIOException(
                    "USDA FoodData Central food details could not be reached.", exception);
        }
        catch (JSONException exception) {
            throw new IllegalStateException(
                    "USDA FoodData Central returned invalid food details.", exception);
        }
    }

    @Override
    public Optional<Ingredient> findRecipePortion(String recipeId, Ingredient ingredient,
                                                  Integer knownServings) {
        final String unit = normalizeMeasure(ingredient.getNormalizedUnit());
        final boolean perServing = "to serve".equals(unit);
        final Number portions = perServing ? (Number) knownServings : ingredient.getQuantity();
        if (portions == null || (perServing && ingredient.hasKnownQuantity())) {
            return Optional.empty();
        }

        final String prefix = unit + "|";
        return referenceWeights("recipe:" + recipeId + "|" + ingredient.getName()).entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix))
                .findFirst()
                .flatMap(entry -> {
                    final double grams = entry.getValue() * portions.doubleValue();
                    return Double.isFinite(grams) && grams > 0.0
                            ? Optional.of(new Ingredient(entry.getKey().substring(prefix.length()), grams, "g"))
                            : Optional.empty();
                });
    }

    @Override
    public Optional<Double> estimateWeightInGrams(Ingredient ingredient) {
        if (ingredient == null || !ingredient.hasKnownQuantity()) {
            return Optional.empty();
        }

        final String unit = ingredient.getNormalizedUnit();
        final Long fdcId = selectedFoodIds.get(Ingredient.foodNameKey(ingredient.getName()));
        Double gramsPerUnit = fdcId == null ? null : referenceWeights("fdc:" + fdcId).get(unit);
        if (gramsPerUnit == null) {
            gramsPerUnit = referenceWeights(ingredient.getName()).get(unit);
        }
        if (gramsPerUnit == null) {
            return Optional.empty();
        }

        final double totalGrams = ingredient.getQuantity() * gramsPerUnit;
        return Double.isFinite(totalGrams) && totalGrams > 0.0
                ? Optional.of(totalGrams) : Optional.empty();
    }

    private Map<String, Double> referenceWeights(String foodName) {
        final Map<String, Double> exact = REFERENCES.get(normalizeMeasure(foodName));
        return exact == null
                ? REFERENCES.getOrDefault(UsdaFoodMatcher.identityKey(foodName), Map.of()) : exact;
    }

    private Optional<IngredientNutritionData> referenceNutrition(String foodName, boolean seasoningOnly) {
        final Map<String, Double> values = referenceWeights(foodName);
        final boolean seasoning = values.containsKey(SEASONING_KEY);
        if (!values.keySet().containsAll(NUTRIENT_KEYS) || (seasoningOnly && !seasoning)) {
            return Optional.empty();
        }
        final Map<String, Double> portions = new LinkedHashMap<>(values);
        portions.keySet().removeAll(NUTRIENT_KEYS);
        portions.remove(SEASONING_KEY);
        final Double density = portions.remove(DENSITY_UNIT);
        return Optional.of(new IngredientNutritionData(
                values.get("kcal_per_100g"), values.get("protein_per_100g"),
                values.get("carbs_per_100g"), values.get("fat_per_100g"), true,
                "Published reference nutrition for " + foodName + ".", portions, seasoning, density));
    }

    private static Map<String, Map<String, Double>> loadReferences() {
        final InputStream input = UsdaNutritionDataAccess.class
                .getResourceAsStream(REFERENCE_RESOURCE);
        if (input == null) {
            throw new IllegalStateException(
                    "Ingredient weight reference resource is missing.");
        }
        final Map<String, Map<String, Double>> references = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            if (!"food\tmeasure\tvalue".equals(reader.readLine())) {
                throw new IOException("Invalid ingredient weight reference header.");
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                final String[] fields = line.split("\t", -1);
                if (fields.length != 3) {
                    throw new IOException("Invalid ingredient weight reference row.");
                }
                final double value = Double.parseDouble(fields[2]);
                if (!Double.isFinite(value) || value < 0.0
                        || (value == 0.0 && !NUTRIENT_KEYS.contains(fields[1]))) {
                    throw new IOException("Invalid ingredient weight reference value.");
                }
                references.computeIfAbsent(normalizeMeasure(fields[0]),
                                ignored -> new LinkedHashMap<>())
                        .put(fields[1], value);
            }
        }
        catch (IOException exception) {
            throw new UncheckedIOException(
                    "Could not load ingredient weight references.", exception);
        }
        final Map<String, Map<String, Double>> immutable = new LinkedHashMap<>();
        references.forEach((food, weights) -> immutable.put(food, Map.copyOf(weights)));
        return Map.copyOf(immutable);
    }

    private static String normalizeMeasure(String value) {
        return value.toLowerCase(Locale.ROOT).trim()
                .replaceAll("[^a-z0-9]+", " ").trim();
    }

    private String createSearchUrl() {
        return proxyUrl == null ? SEARCH_URL + "?api_key=" + encode(apiKey)
                : proxyUrl + "/fdc/v1/foods/search";
    }

    private String createFoodDetailsUrl(long fdcId) {
        return proxyUrl == null ? FOOD_DETAILS_URL + fdcId + "?api_key=" + encode(apiKey)
                : proxyUrl + "/fdc/v1/food/" + fdcId;
    }

    private String createSearchRequestBody(String ingredientName) {
        final JSONArray dataTypes = new JSONArray();
        for (String dataType : SEARCH_DATA_TYPES) {
            dataTypes.put(dataType);
        }
        return new JSONObject()
                .put("query", Ingredient.foodNameKey(ingredientName))
                .put("pageSize", SEARCH_RESULT_LIMIT)
                .put("dataType", dataTypes)
                .toString();
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private Optional<IngredientNutritionData> selectNutrition(JSONArray foods, String key,
                                                              String matchName, boolean broaderEquivalent, boolean seasoningOnly, boolean completeOnly) {
        final List<UsdaFoodMatcher.Candidate> candidates = new ArrayList<>();
        final List<IngredientNutritionData> nutritionValues = new ArrayList<>();
        final List<Long> foodIds = new ArrayList<>();
        for (int index = 0; index < foods.length(); index++) {
            final JSONObject food = foods.optJSONObject(index);
            if (food == null || !isBasicFood(food)) {
                continue;
            }

            final Optional<IngredientNutritionData> nutrition =
                    parseFood(food, broaderEquivalent, completeOnly);
            if (nutrition.isPresent() && (!seasoningOnly || nutrition.get().isSeasoning())) {
                candidates.add(toCandidate(food));
                nutritionValues.add(nutrition.get());
                foodIds.add(food.optLong("fdcId", -1L));
            }
        }
        final Optional<UsdaFoodMatcher.Match> match =
                foodMatcher.findBestMatchWithMetadata(matchName, candidates);
        return match.map(selected -> {
            final int selectedIndex = selected.getCandidateIndex();
            final long fdcId = foodIds.get(selectedIndex);
            if (fdcId >= 0) {
                selectedFoodIds.put(key, fdcId);
                for (int i = 0; i < candidates.size(); i++) {
                    final long equivalentId = foodIds.get(i);
                    if (equivalentId >= 0 && equivalentId != fdcId
                            && candidates.get(selectedIndex).hasSameDescription(candidates.get(i))) {
                        equivalentPortionFoodIds.put(key, equivalentId);
                        break;
                    }
                }
            }
            return withReferenceDensity(nutritionValues.get(selectedIndex), matchName);
        });
    }

    private IngredientNutritionData withReferenceDensity(
            IngredientNutritionData nutrition, String foodName) {
        final Double density = referenceWeights(foodName).get(DENSITY_UNIT);
        if (density == null) {
            return nutrition;
        }
        return new IngredientNutritionData(
                nutrition.getCaloriesKcalPer100g(), nutrition.getProteinGPer100g(),
                nutrition.getCarbohydratesGPer100g(), nutrition.getFatGPer100g(),
                nutrition.isEstimatedNutritionData(), nutrition.getNote(),
                nutrition.getPortionWeightsG(), nutrition.isSeasoning(), density);
    }

    private UsdaFoodMatcher.Candidate toCandidate(JSONObject food) {
        return new UsdaFoodMatcher.Candidate(food.optString("description", ""),
                food.optString("dataType", ""), food.optString("foodCategory", ""));
    }

    private boolean isBasicFood(JSONObject food) {
        final String dataType = food.optString("dataType", "").trim();
        return dataType.isEmpty()
                || "Foundation".equalsIgnoreCase(dataType)
                || "SR Legacy".equalsIgnoreCase(dataType)
                || dataType.toLowerCase(Locale.ROOT).contains("survey");
    }

    private Optional<IngredientNutritionData> parseFood(
            JSONObject food, boolean broaderEquivalent, boolean completeOnly) {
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
            }
            else if (nutrientId == PROTEIN && isUnit(unit, "G")) {
                protein = value;
            }
            else if (nutrientId == CARBOHYDRATES && isUnit(unit, "G")) {
                carbohydrates = value;
            }
            else if (nutrientId == FAT && isUnit(unit, "G")) {
                fat = value;
            }
        }

        if ((calories == null && protein == null && carbohydrates == null && fat == null)
                || ((completeOnly || "Foundation".equalsIgnoreCase(food.optString("dataType", "").trim()))
                && (calories == null || protein == null || carbohydrates == null || fat == null))) {
            return Optional.empty();
        }

        final JSONObject categoryObject = food.optJSONObject("foodCategory");
        final String category = categoryObject == null ? food.optString("foodCategory", "")
                : categoryObject.optString("description", "");
        return Optional.of(new IngredientNutritionData(
                calories, protein, carbohydrates, fat, broaderEquivalent,
                createSourceNote(food), extractPortionWeights(food),
                isSeasoningCategory(category), null));
    }

    private Map<String, Double> extractPortionWeights(JSONObject food) {
        final String foodName = normalizeMeasure(food.optString("description", "")
                .split(",", 2)[0]);
        final Map<String, Double> weights = new LinkedHashMap<>();
        final Map<String, Integer> priorities = new LinkedHashMap<>();
        final Set<String> ambiguousUnits = new HashSet<>();
        addPortions(food.optJSONArray("foodMeasures"), foodName, weights,
                priorities, ambiguousUnits);
        addPortions(food.optJSONArray("foodPortions"), foodName, weights,
                priorities, ambiguousUnits);
        return weights;
    }

    private void addPortions(JSONArray portions,
                             String foodName,
                             Map<String, Double> weights,
                             Map<String, Integer> priorities,
                             Set<String> ambiguousUnits) {
        if (portions == null) {
            return;
        }
        for (int index = 0; index < portions.length(); index++) {
            final JSONObject portion = portions.optJSONObject(index);
            if (portion == null) {
                continue;
            }
            final double amount = portionAmount(portion);
            final double totalGrams = portion.optDouble("gramWeight", Double.NaN);
            final PortionUnit portionUnit = portionUnit(portion, foodName);
            if (portionUnit == null || !Double.isFinite(totalGrams)
                    || totalGrams <= 0.0 || !Double.isFinite(amount) || amount <= 0.0) {
                continue;
            }
            final boolean fluidOunce = "fl oz".equals(portionUnit.unit);
            final String unit = fluidOunce ? "ml" : portionUnit.unit;
            final double grams = totalGrams / (fluidOunce
                    ? amount * Ingredient.millilitresPerUnit("fl oz") : amount);
            final Integer existingPriority = priorities.get(unit);
            if (existingPriority != null && portionUnit.priority < existingPriority) {
                weights.put(unit, grams);
                priorities.put(unit, portionUnit.priority);
                ambiguousUnits.remove(unit);
                continue;
            }
            if (existingPriority != null && portionUnit.priority > existingPriority) {
                continue;
            }
            if (ambiguousUnits.contains(unit)) {
                continue;
            }
            final Double existing = weights.get(unit);
            if (existing == null) {
                weights.put(unit, grams);
                priorities.put(unit, portionUnit.priority);
            }
            else if (Math.abs(existing - grams) > 0.001) {
                weights.remove(unit);
                ambiguousUnits.add(unit);
            }
        }
    }

    private double portionAmount(JSONObject portion) {
        if (portion.has("amount") && !portion.isNull("amount")) {
            return portion.optDouble("amount", Double.NaN);
        }
        final String text = portion.optString("disseminationText",
                portion.optString("portionDescription", "")).trim();
        final Matcher matcher = LEADING_PORTION_AMOUNT.matcher(text);
        if (!matcher.matches()) {
            return text.isEmpty() ? 1.0 : Double.NaN;
        }
        if (matcher.group(4) != null) {
            return Double.parseDouble(matcher.group(4));
        }
        final double whole = matcher.group(1) == null
                ? 0.0 : Double.parseDouble(matcher.group(1));
        final double denominator = Double.parseDouble(matcher.group(3));
        return denominator == 0.0 ? Double.NaN
                : whole + Double.parseDouble(matcher.group(2)) / denominator;
    }

    private PortionUnit portionUnit(JSONObject portion, String foodName) {
        final String label = portion.optString("disseminationText",
                portion.optString("portionDescription", portion.optString("modifier", ""))).trim();
        final Matcher matcher = LEADING_PORTION_AMOUNT.matcher(label);
        final String serving = matcher.matches() && matcher.group(5) != null
                ? normalizeMeasure(matcher.group(5).replaceAll("\\([^)]*\\)", "")) : "";
        final JSONObject measureUnit = portion.optJSONObject("measureUnit");
        final String structuredUnit = portion.optString("measureUnitName",
                measureUnit == null ? "" : measureUnit.optString("name", ""));
        final String portionLabel = serving.isEmpty()
                ? normalizeMeasure(label.replaceAll("\\([^)]*\\)", "")) : serving;
        if (FLUID_OUNCE.matcher(portionLabel).matches()
                || FLUID_OUNCE.matcher(normalizeMeasure(structuredUnit)).matches()) {
            // An explicit yield describes a different preparation.
            return portionLabel.contains("yields") ? null : new PortionUnit("fl oz", 1);
        }
        final String packageLabel = portionLabel.replaceFirst(
                "^(small|medium|large|standard|regular|individual) ", "");
        final String packageUnit = Ingredient.normalizeUnitToken(
                structuredUnit.isBlank() || "undetermined".equalsIgnoreCase(structuredUnit)
                        ? packageLabel.split(" ", 2)[0] : structuredUnit);
        if (Ingredient.isPackageUnit(packageUnit)) {
            if (portionLabel.matches("^(small|medium|large) .*")) {
                return null;
            }
            final boolean typical = portionLabel.startsWith("standard ")
                    || portionLabel.startsWith("regular ") || portionLabel.contains("drained solids");
            return new PortionUnit(packageUnit, typical ? 0 : 1);
        }

        final StringBuilder text = new StringBuilder();
        appendPortionText(text, portion.optString("disseminationText", ""));
        appendPortionText(text, portion.optString("portionDescription", ""));
        appendPortionText(text, portion.optString("modifier", ""));
        appendPortionText(text, portion.optString("measureUnitName", ""));
        appendPortionText(text, portion.optString("measureUnitAbbreviation", ""));
        if (measureUnit != null) {
            appendPortionText(text, measureUnit.optString("name", ""));
            appendPortionText(text, measureUnit.optString("abbreviation", ""));
        }

        final String normalized = normalizeMeasure(text.toString()
                .replaceAll("\\([^)]*\\)", ""));
        for (String word : normalized.split("\\s+")) {
            final String unit = Ingredient.normalizeUnitToken(word);
            if (unit != null && !"pc".equals(unit)
                    && (Ingredient.isCountUnit(unit) || Ingredient.millilitresPerUnit(unit) != null
                    || "pinch".equals(unit))) {
                return new PortionUnit(unit, 0);
            }
        }
        // Match a whole-food label, or an explicit standalone count or size.
        final String portionFood = portionLabel.replaceFirst(
                "^(regular|standard|whole|small|medium|large) ", "");
        if (WHOLE_PORTION_LABELS.contains(UsdaFoodMatcher.identityKey(portionFood))
                || (!foodName.isEmpty() && UsdaFoodMatcher.identityKey(foodName)
                .equals(UsdaFoodMatcher.identityKey(portionFood.replaceFirst(" unpeeled$", ""))))
                || (portionLabel.isEmpty()
                && WHOLE_PORTION_LABELS.contains(UsdaFoodMatcher.identityKey(structuredUnit)))) {
            final int priority = portionLabel.matches("^(regular|standard|medium)( |$).*") ? 0
                    : portionLabel.matches("^(small|large)( |$).*") ? 2 : 1;
            return new PortionUnit("pc", priority);
        }
        return null;
    }

    private boolean isSeasoningCategory(String foodCategory) {
        final String normalized = normalizeMeasure(foodCategory);
        return normalized.contains("spice") || normalized.contains("herb")
                || normalized.contains("seasoning");
    }

    private void appendPortionText(StringBuilder target, String value) {
        if (value != null && !value.isBlank()) {
            target.append(' ').append(value);
        }
    }

    private int energyPriority(int nutrientId) {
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

    private boolean isUnit(String actual, String expected) {
        return expected.equalsIgnoreCase(actual);
    }

    private String createSourceNote(JSONObject food) {
        final String description = food.optString("description", "selected food").trim();
        final long fdcId = food.optLong("fdcId", -1L);
        final String identifier = fdcId < 0 ? "" : " (FDC ID " + fdcId + ")";
        return "USDA FoodData Central match: " + description + identifier + ".";
    }

    static String post(String url, String requestBody) throws IOException {
        final HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(READ_TIMEOUT_MILLISECONDS))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        requestBody, StandardCharsets.UTF_8))
                .build();
        try {
            final HttpResponse<String> response = HTTP_CLIENT.send(
                    request, HttpResponse.BodyHandlers.ofString(
                            StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IOException(
                        "USDA FoodData Central returned status "
                                + response.statusCode() + ".");
            }
            return response.body().endsWith("\n")
                    ? response.body() : response.body() + "\n";
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("USDA FoodData Central request was interrupted.",
                    exception);
        }
    }

    static String get(String url) throws IOException {
        final HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(READ_TIMEOUT_MILLISECONDS))
                .header("Accept", "application/json")
                .GET()
                .build();
        try {
            final HttpResponse<String> response = HTTP_CLIENT.send(
                    request, HttpResponse.BodyHandlers.ofString(
                            StandardCharsets.UTF_8));
            if (response.statusCode() != 200) {
                throw new IOException(
                        "USDA FoodData Central returned status "
                                + response.statusCode() + ".");
            }
            return response.body();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("USDA FoodData Central request was interrupted.",
                    exception);
        }
    }

    /** Small HTTP seam that keeps ordinary unit tests offline. */
    @FunctionalInterface
    interface HttpGateway {
        String get(String url) throws IOException;
    }

    /** HTTP seam that exposes the USDA search request body to focused tests. */
    @FunctionalInterface
    interface SearchGateway {
        String post(String url, String requestBody) throws IOException;
    }

    /** HTTP seam for selected-food details used by count resolution. */
    @FunctionalInterface
    interface DetailGateway {
        String get(String url) throws IOException;
    }

    /** Canonical USDA portion unit and its preference for a typical piece. */
    private static final class PortionUnit {
        private final String unit;
        private final int priority;

        PortionUnit(String unit, int priority) {
            this.unit = unit;
            this.priority = priority;
        }
    }
}
