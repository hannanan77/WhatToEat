package data_access;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import data_access.UsdaHttpClient.DetailGateway;
import data_access.UsdaHttpClient.SearchGateway;
import entity.Ingredient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.IngredientWeightLookup;
import use_case.view_nutrition.NutritionDataAccessInterface;

/**
 * Retrieves per-100-gram nutrition values from USDA FoodData Central.
 * Selects the most suitable basic food match with supported nutrients.
 */
public class UsdaNutritionDataAccess
        implements NutritionDataAccessInterface, IngredientWeightLookup {

    /** Shared immutable classpath references for all Adapter instances. */
    private static final IngredientReferenceStore REFERENCES =
            IngredientReferenceStore.loadResource();

    /** Sends requests to the configured USDA endpoint. */
    private final UsdaHttpClient client;
    /** Parses JSON from USDA search and detail responses. */
    private final UsdaResponseParser responseParser = new UsdaResponseParser();
    private final UsdaFoodMatcher foodMatcher = new UsdaFoodMatcher();
    private final Map<String, Optional<IngredientNutritionData>> cache =
            new ConcurrentHashMap<>();
    private final Map<String, Optional<IngredientNutritionData>> portionCache =
            new ConcurrentHashMap<>();
    private final Map<String, Long> selectedFoodIds = new ConcurrentHashMap<>();
    private final Map<String, Long> equivalentPortionFoodIds = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, Double>> detailPortionCache = new ConcurrentHashMap<>();

    /** Uses the shared USDA proxy, with an optional URL override. */
    public UsdaNutritionDataAccess() {
        this(UsdaHttpClient.forProxy(System.getenv("USDA_PROXY_URL")));
    }

    /**
     * Creates an Adapter with one gateway for deterministic responses.
     * @param apiKey test credential for direct USDA URLs
     * @param gateway supplies search and detail response bodies
     */
    UsdaNutritionDataAccess(final String apiKey,
            final DetailGateway gateway) {
        this(apiKey, (url, requestBody) -> gateway.get(url), gateway);
    }

    /**
     * Creates an Adapter with a search-only gateway.
     * @param apiKey test credential for direct USDA URLs
     * @param gateway supplies search responses
     */
    UsdaNutritionDataAccess(final String apiKey, final SearchGateway gateway) {
        this(apiKey, gateway, url -> {
            throw new IOException("Food details gateway is not configured.");
        });
    }

    /**
     * Creates an Adapter with separately supplied gateways.
     * @param apiKey test credential for direct USDA URLs
     * @param search supplies search responses
     * @param details supplies detail responses
     */
    UsdaNutritionDataAccess(final String apiKey, final SearchGateway search,
            final DetailGateway details) {
        this(new UsdaHttpClient(apiKey, null, search, details));
    }

    private UsdaNutritionDataAccess(final UsdaHttpClient httpClient) {
        this.client = httpClient;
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
        client.requireConfiguration();

        final String normalizedName = Ingredient.foodNameKey(ingredientName);
        if (normalizedName.isEmpty()) {
            return Optional.empty();
        }
        return cache.computeIfAbsent(lookupKey(normalizedName, seasoningOnly),
                key -> loadNutrition(normalizedName, key, seasoningOnly));
    }

    /**
     * Looks up nutrition and any documented portions for the selected food.
     * @param ingredientName food to look up
     * @return matched nutrition with available portions, or empty if unmatched
     */
    public Optional<IngredientNutritionData> findNutritionWithPortions(
            final String ingredientName) {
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
                    REFERENCES.nutrition(ingredientName, seasoningOnly)
                            .or(() -> fallbacks.entrySet().stream()
                                    .filter(entry -> !entry.getValue())
                                    .flatMap(entry -> REFERENCES.nutrition(
                                            entry.getKey(), seasoningOnly)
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
        return responseParser.searchResults(client.search(name));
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
            return responseParser.detailPortions(client.details(fdcId));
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
    public Optional<Ingredient> findRecipePortion(final String recipeId,
            final Ingredient ingredient, final Integer knownServings) {
        return REFERENCES.recipePortion(recipeId, ingredient, knownServings);
    }

    @Override
    public Optional<Double> estimateWeightInGrams(Ingredient ingredient) {
        if (ingredient == null || !ingredient.hasKnownQuantity()) {
            return Optional.empty();
        }

        final String unit = ingredient.getNormalizedUnit();
        final Long fdcId = selectedFoodIds.get(Ingredient.foodNameKey(ingredient.getName()));
        Double gramsPerUnit = fdcId == null ? null
                : REFERENCES.weights("fdc:" + fdcId).get(unit);
        if (gramsPerUnit == null) {
            gramsPerUnit = REFERENCES.weights(ingredient.getName()).get(unit);
        }
        if (gramsPerUnit == null) {
            return Optional.empty();
        }

        final double totalGrams = ingredient.getQuantity() * gramsPerUnit;
        return Double.isFinite(totalGrams) && totalGrams > 0.0
                ? Optional.of(totalGrams) : Optional.empty();
    }

    private Optional<IngredientNutritionData> selectNutrition(JSONArray foods, String key,
                                                              String matchName, boolean broaderEquivalent, boolean seasoningOnly, boolean completeOnly) {
        final List<UsdaFoodMatcher.Candidate> candidates = new ArrayList<>();
        final List<IngredientNutritionData> nutritionValues = new ArrayList<>();
        final List<Long> foodIds = new ArrayList<>();
        for (int index = 0; index < foods.length(); index++) {
            final JSONObject food = foods.optJSONObject(index);
            if (food == null || !responseParser.isBasicFood(food)) {
                continue;
            }

            final Optional<IngredientNutritionData> nutrition =
                    responseParser.parseFood(
                            food, broaderEquivalent, completeOnly);
            if (nutrition.isPresent() && (!seasoningOnly || nutrition.get().isSeasoning())) {
                candidates.add(responseParser.toCandidate(food));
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
        final Double density = REFERENCES.density(foodName);
        if (density == null) {
            return nutrition;
        }
        return new IngredientNutritionData(
                nutrition.getCaloriesKcalPer100g(), nutrition.getProteinGPer100g(),
                nutrition.getCarbohydratesGPer100g(), nutrition.getFatGPer100g(),
                nutrition.isEstimatedNutritionData(), nutrition.getNote(),
                nutrition.getPortionWeightsG(), nutrition.isSeasoning(), density);
    }
}
