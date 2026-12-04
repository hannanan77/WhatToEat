package data_access.nutrition;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import data_access.nutrition.UsdaHttpClient.DetailGateway;
import data_access.nutrition.UsdaHttpClient.SearchGateway;
import entity.Ingredient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.IngredientWeightLookup;
import use_case.view_nutrition.NutritionAccessException;
import use_case.view_nutrition.NutritionDataAccessInterface;

/**
 * Retrieves per-100-gram nutrition values from USDA FoodData Central.
 * Selects the most suitable basic food match with supported nutrients.
 */
public class UsdaNutritionDataAccess
        implements NutritionDataAccessInterface, IngredientWeightLookup {

    /** Shared immutable references for production and default test wiring. */
    private static final IngredientReferenceStore DEFAULT_REFERENCES =
            IngredientReferenceStore.loadResource();
    /** Namespace used by USDA record references. */
    private static final String FDC_REFERENCE_PREFIX = "fdc:";

    /** Sends requests to the configured USDA endpoint. */
    private final UsdaHttpClient client;
    /** Local weights and nutrition tied to records or recipe measurements. */
    private final IngredientReferenceStore references;
    /** Parses JSON from USDA search and detail responses. */
    private final UsdaResponseParser responseParser = new UsdaResponseParser();
    private final UsdaFoodMatcher foodMatcher = new UsdaFoodMatcher();
    /** Cached matches keyed by normalized name and lookup mode. */
    private final Map<String, Optional<FoodSelection>> cache =
            new ConcurrentHashMap<>();
    private final Map<String, Optional<IngredientNutritionData>> portionCache =
            new ConcurrentHashMap<>();
    private final Map<Long, Map<String, Double>> detailPortionCache = new ConcurrentHashMap<>();

    /** Uses the shared USDA proxy, with an optional URL override. */
    public UsdaNutritionDataAccess() {
        this(UsdaHttpClient.forProxy(System.getenv("USDA_PROXY_URL")),
                DEFAULT_REFERENCES);
    }

    /**
     * Creates an Adapter with one gateway for deterministic responses.
     * @param apiKey test credential for direct USDA URLs
     * @param gateway supplies search and detail response bodies
     */
    UsdaNutritionDataAccess(
            final String apiKey, final DetailGateway gateway) {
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
    UsdaNutritionDataAccess(
            final String apiKey, final SearchGateway search,
            final DetailGateway details) {
        this(apiKey, search, details, DEFAULT_REFERENCES);
    }

    UsdaNutritionDataAccess(
            final String apiKey, final SearchGateway search,
            final DetailGateway details,
            final IngredientReferenceStore referenceStore) {
        this(new UsdaHttpClient(apiKey, null, search, details), referenceStore);
    }

    private UsdaNutritionDataAccess(
            final UsdaHttpClient httpClient,
            final IngredientReferenceStore referenceStore) {
        this.client = httpClient;
        this.references = referenceStore;
    }

    @Override
    public Optional<IngredientNutritionData> findNutrition(String ingredientName) {
        return findFood(ingredientName, false).map(food -> food.nutrition);
    }

    private Optional<FoodSelection> findFood(
            final String ingredientName, final boolean seasoningOnly) {
        if (ingredientName == null || ingredientName.isBlank()) {
            return Optional.empty();
        }
        client.requireConfiguration();

        final String normalizedName = Ingredient.foodNameKey(ingredientName);
        if (normalizedName.isEmpty()) {
            return Optional.empty();
        }
        return cache.computeIfAbsent(lookupKey(normalizedName, seasoningOnly),
                ignored -> loadNutrition(normalizedName, seasoningOnly));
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
        final Optional<FoodSelection> match = findFood(
                ingredientName, seasoningOnly);
        if (match.isEmpty()) {
            return Optional.empty();
        }
        final FoodSelection food = match.orElseThrow();
        final IngredientNutritionData nutrition = food.nutrition;
        if (requestedUnits != null && !requestedUnits.isEmpty()
                && requestedUnits.stream().allMatch(unit ->
                        nutrition.getPortionWeightG(unit).isPresent())) {
            return Optional.of(nutrition);
        }
        final String key = lookupKey(Ingredient.foodNameKey(ingredientName),
                seasoningOnly);
        Optional<IngredientNutritionData> withPortions = Optional.of(nutrition);
        try {
            withPortions = portionCache.computeIfAbsent(key, ignored ->
                    Optional.of(addPortionWeights(
                            nutrition, food.selectedId, null)));
            final Long equivalent = food.equivalentPortionId;
            final IngredientNutritionData selected = withPortions.orElseThrow();
            if (equivalent != null && requestedUnits != null && requestedUnits.stream()
                    .anyMatch(unit -> selected.getPortionWeightG(unit).isEmpty())) {
                return Optional.of(addPortionWeights(selected, equivalent, requestedUnits));
            }
        }
        catch (NutritionAccessException exception) {
            return withPortions.map(data -> data.withPortionLookupFailure(
                    NutritionAccessException.MESSAGE));
        }
        catch (UncheckedIOException | JSONException exception) {
            // Report the limitation without caching the failed details.
            return withPortions.map(
                    IngredientNutritionData::withPortionLookupFailure);
        }
        return withPortions;
    }

    private String lookupKey(String name, boolean seasoningOnly) {
        return seasoningOnly ? "\u0000" + name : name;
    }

    private Optional<FoodSelection> loadNutrition(
            final String ingredientName, final boolean seasoningOnly) {
        try {
            final JSONArray foods = searchFoods(ingredientName);
            final Map<String, Boolean> fallbacks = foodMatcher.fallbackNames(ingredientName);
            final Optional<IngredientNutritionData> reference =
                    references.nutrition(ingredientName, seasoningOnly)
                            .or(() -> fallbacks.entrySet().stream()
                                    .filter(entry -> !entry.getValue())
                                    .flatMap(entry -> references.nutrition(
                                            entry.getKey(), seasoningOnly)
                                            .stream())
                                    .findFirst());
            final boolean completeOnly = fallbacks.containsValue(true) || reference.isPresent();
            final Optional<FoodSelection> match = selectFood(
                    foods, ingredientName, false, seasoningOnly, completeOnly);
            if (match.isPresent()) {
                return match;
            }
            for (Map.Entry<String, Boolean> fallback : fallbacks.entrySet()) {
                final Optional<FoodSelection> local = selectFood(
                        foods, fallback.getKey(), fallback.getValue(),
                        seasoningOnly, completeOnly);
                if (local.isPresent()) {
                    return local;
                }
            }
            for (Map.Entry<String, Boolean> fallback : fallbacks.entrySet()) {
                final Optional<FoodSelection> result = selectFood(
                        searchFoods(fallback.getKey()), fallback.getKey(),
                        fallback.getValue(), seasoningOnly, completeOnly);
                if (result.isPresent()) {
                    return result;
                }
            }
            if (fallbacks.isEmpty() && reference.isEmpty()
                    && !foodMatcher.hasExplicitPreparation(ingredientName)) {
                return selectFood(searchFoods(ingredientName + " raw"),
                        ingredientName, false, seasoningOnly, false);
            }
            return reference.map(data -> new FoodSelection(data, null, null))
                    .or(() -> completeOnly
                            ? selectFood(foods, ingredientName, false,
                                    seasoningOnly, false)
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
        return nutrition.withLookupDetails(portions,
                nutrition.getCategoryDensityGPerMl(),
                nutrition.getSelectedFoodIdentity().orElse(null));
    }

    private Map<String, Double> loadPortionWeights(long fdcId) {
        try {
            return responseParser.detailPortions(client.details(fdcId));
        }
        catch (IOException exception) {
            throw new UncheckedIOException(
                    "USDA FoodData Central food details could not be reached.", exception);
        }
    }

    @Override
    public Optional<Ingredient> findRecipePortion(final String recipeId,
            final Ingredient ingredient, final Integer knownServings) {
        return references.recipePortion(recipeId, ingredient, knownServings);
    }

    @Override
    public Optional<Double> estimateWeightInGrams(
            final Ingredient ingredient,
            final Optional<String> selectedFoodIdentity) {
        if (ingredient == null || !ingredient.hasKnownQuantity()) {
            return Optional.empty();
        }

        final String unit = ingredient.getNormalizedUnit();
        Double gramsPerUnit = selectedFoodIdentity
                .filter(identity -> identity.startsWith(FDC_REFERENCE_PREFIX))
                .map(identity -> references.weights(identity).get(unit))
                .orElse(null);
        if (gramsPerUnit == null) {
            gramsPerUnit = references.weights(ingredient.getName()).get(unit);
        }
        if (gramsPerUnit == null) {
            return Optional.empty();
        }

        final double totalGrams = ingredient.getQuantity() * gramsPerUnit;
        return Double.isFinite(totalGrams) && totalGrams > 0.0
                ? Optional.of(totalGrams) : Optional.empty();
    }

    private Optional<FoodSelection> selectFood(
            final JSONArray foods, final String matchName,
            final boolean broaderEquivalent, final boolean seasoningOnly,
            final boolean completeOnly) {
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
            final int index = selected.getCandidateIndex();
            final long fdcId = foodIds.get(index);
            final Long selectedId = fdcId < 0 ? null : fdcId;
            final Long equivalentPortionId = selectedId == null ? null
                    : findEquivalentPortionId(
                            candidates, foodIds, index, fdcId);
            final IngredientNutritionData nutrition = withReferenceMetadata(
                    nutritionValues.get(index), matchName, selectedId);
            return new FoodSelection(
                    nutrition, selectedId, equivalentPortionId);
        });
    }

    private Long findEquivalentPortionId(
            final List<UsdaFoodMatcher.Candidate> candidates,
            final List<Long> foodIds, final int index, final long selectedId) {
        for (int i = 0; i < candidates.size(); i++) {
            final long equivalent = foodIds.get(i);
            if (equivalent >= 0 && equivalent != selectedId
                    && candidates.get(index)
                            .hasSameDescription(candidates.get(i))) {
                return equivalent;
            }
        }
        return null;
    }

    private IngredientNutritionData withReferenceMetadata(
            final IngredientNutritionData nutrition, final String foodName,
            final Long selectedId) {
        final Double density = references.density(foodName);
        final String identity = selectedId == null ? null
                : FDC_REFERENCE_PREFIX + selectedId;
        if (density == null && identity == null) {
            return nutrition;
        }
        return nutrition.withLookupDetails(
                nutrition.getPortionWeightsG(), density, identity);
    }

    /** Keeps nutrition and both associated record IDs in one cache entry. */
    private static final class FoodSelection {
        /** Nutrition for the primary matched food. */
        private final IngredientNutritionData nutrition;
        /** Primary USDA record, if available. */
        private final Long selectedId;
        /** Equivalent record used only to fill missing portions. */
        private final Long equivalentPortionId;

        FoodSelection(
                final IngredientNutritionData data, final Long primary,
                final Long equivalent) {
            this.nutrition = data;
            this.selectedId = primary;
            this.equivalentPortionId = equivalent;
        }
    }
}
