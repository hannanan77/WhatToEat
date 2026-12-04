package data_access.nutrition;

import java.io.OutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import entity.Ingredient;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.IngredientWeightLookup;
import use_case.view_nutrition.NutritionDataAccessInterface;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsdaNutritionDataAccessTest {

    private static final double TOLERANCE = 0.000_001;

    @Test
    void testReadsSupportedNutrientsFromFirstUsableMatch() {
        String response = "{\"foods\":["
                + "{\"fdcId\":1,\"description\":\"Unsupported food\","
                + "\"foodNutrients\":[{\"nutrientId\":1087,"
                + "\"unitName\":\"MG\",\"value\":10}]},"
                + "{\"fdcId\":123,\"description\":\"Rice, brown, cooked\","
                + "\"foodNutrients\":["
                + nutrient(1008, "KCAL", 129.0) + ","
                + nutrient(2047, "KCAL", 130.0) + ","
                + nutrient(1003, "G", 2.7) + ","
                + nutrient(1005, "G", 28.2) + ","
                + nutrient(1004, "G", 0.3) + "]}]}";
        AtomicReference<String> requestedUrl = new AtomicReference<>();
        AtomicReference<String> requestedBody = new AtomicReference<>();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "test-key", (url, requestBody) -> {
            requestedUrl.set(url);
            requestedBody.set(requestBody);
            return response;
        });

        Optional<IngredientNutritionData> result =
                dataAccess.findNutrition("brown rice");

        assertTrue(result.isPresent());
        IngredientNutritionData nutrition = result.get();
        assertEquals(130.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertEquals(2.7, nutrition.getProteinGPer100g(), TOLERANCE);
        assertEquals(28.2, nutrition.getCarbohydratesGPer100g(), TOLERANCE);
        assertEquals(0.3, nutrition.getFatGPer100g(), TOLERANCE);
        assertFalse(nutrition.isEstimatedNutritionData());
        assertTrue(nutrition.getNote().contains("Rice, brown, cooked"));
        assertTrue(nutrition.getNote().contains("FDC ID 123"));
        assertEquals(UsdaHttpClient.SEARCH_URL + "?api_key=test-key",
                requestedUrl.get());
        assertFalse(requestedUrl.get().contains("dataType="));

        JSONObject searchRequest = new JSONObject(requestedBody.get());
        assertEquals("brown rice", searchRequest.getString("query"));
        assertEquals(20, searchRequest.getInt("pageSize"));
        JSONArray dataTypes = searchRequest.getJSONArray("dataType");
        assertEquals(3, dataTypes.length());
        assertEquals("Foundation", dataTypes.getString(0));
        assertEquals("SR Legacy", dataTypes.getString(1));
        assertEquals("Survey (FNDDS)", dataTypes.getString(2));
    }

    @Test
    void testHttpSearchUsesPostWithJsonContentType() throws Exception {
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/fdc/v1/foods/search", exchange -> {
            method.set(exchange.getRequestMethod());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            byte[] response = "{\"foods\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort()
                    + "/fdc/v1/foods/search?api_key=test-key";
            String body = new JSONObject().put("query", "rice").toString();

            assertEquals("{\"foods\":[]}\n",
                    UsdaHttpClient.post(url, body));
            assertEquals("POST", method.get());
            assertEquals("application/json", contentType.get());
            assertEquals("rice", new JSONObject(requestBody.get()).getString("query"));
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void testHttpFoodDetailsUsesGet() throws Exception {
        AtomicReference<String> method = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/fdc/v1/food/90", exchange -> {
            method.set(exchange.getRequestMethod());
            byte[] response = "{\"foodPortions\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();

        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort()
                    + "/fdc/v1/food/90?api_key=test-key";

            assertEquals("{\"foodPortions\":[]}",
                    UsdaHttpClient.get(url));
            assertEquals("GET", method.get());
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void testMissingNutrientsRemainUnavailable() {
        String response = "{\"foods\":[{\"description\":\"Peas\","
                + "\"foodNutrients\":["
                + nutrient(1003, "G", 5.4) + ","
                + nutrient(1008, "KJ", 340.0) + "]}]}";
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("peas").orElseThrow();

        assertNull(nutrition.getCaloriesKcalPer100g());
        assertEquals(5.4, nutrition.getProteinGPer100g(), TOLERANCE);
        assertNull(nutrition.getCarbohydratesGPer100g());
        assertNull(nutrition.getFatGPer100g());
    }

    @Test
    void testSelectedFoodExposesReliableHouseholdAndCountPortionWeights() {
        String searchResponse = foods(food(90, "Garlic, raw", "SR Legacy",
                completeNutrients(149.0, 6.4, 33.1, 0.5)));
        String detailsResponse = "{\"fdcId\":90,\"foodPortions\":["
                + "{\"disseminationText\":\"1 clove\",\"gramWeight\":3.0},"
                + "{\"disseminationText\":\"1 tbsp\",\"gramWeight\":8.5},"
                + "{\"disseminationText\":\"1 cup pieces\","
                + "\"gramWeight\":136.0}]}";
        AtomicInteger searchRequests = new AtomicInteger();
        AtomicInteger detailRequests = new AtomicInteger();
        AtomicReference<String> detailsUrl = new AtomicReference<>();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, body) -> {
            searchRequests.incrementAndGet();
            return searchResponse;
        }, url -> {
            detailRequests.incrementAndGet();
            detailsUrl.set(url);
            return detailsResponse;
        });

        IngredientNutritionData nutrition =
                dataAccess.findNutritionWithPortions("Garlic").orElseThrow();

        assertEquals(3.0,
                nutrition.getPortionWeightG("clove").orElseThrow(), TOLERANCE);
        assertEquals(8.5,
                nutrition.getPortionWeightG("tbsp").orElseThrow(), TOLERANCE);
        assertEquals(136.0,
                nutrition.getPortionWeightG("cup").orElseThrow(), TOLERANCE);
        assertEquals("clove",
                nutrition.getUnambiguousCountPortionUnit().orElseThrow());
        assertEquals(UsdaHttpClient.FOOD_DETAILS_URL
                + "90?api_key=key", detailsUrl.get());

        dataAccess.findNutritionWithPortions(" garlic ");
        assertEquals(1, searchRequests.get());
        assertEquals(1, detailRequests.get());
    }

    @Test
    void testConflictingCountSizesDoNotInventAUniversalPieceWeight() {
        String searchResponse = foods(food(91, "Peppers, sweet, red, raw",
                "Foundation", completeNutrients(31.0, 1.0, 6.0, 0.3)));
        String detailsResponse = "{\"fdcId\":91,\"foodPortions\":["
                + "{\"disseminationText\":\"1 small\",\"gramWeight\":74.0},"
                + "{\"disseminationText\":\"1 large\",\"gramWeight\":164.0}]}";
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, body) -> searchResponse, url -> detailsResponse);

        IngredientNutritionData nutrition = dataAccess
                .findNutritionWithPortions("Red sweet peppers").orElseThrow();

        assertTrue(nutrition.getCountPortionWeightG("pc").isEmpty());
        assertTrue(nutrition.getUnambiguousCountPortionWeightG().isEmpty());
    }

    @Test
    void testMediumPortionProvidesDocumentedTypicalPieceWeight() {
        String searchResponse = foods(food(92, "Tomatoes, red, ripe, raw",
                "Foundation", completeNutrients(18.0, 0.9, 3.9, 0.2)));
        String detailsResponse = "{\"fdcId\":92,\"foodPortions\":["
                + "{\"disseminationText\":\"1 small\",\"gramWeight\":91.0},"
                + "{\"disseminationText\":\"1 medium\",\"gramWeight\":123.0},"
                + "{\"disseminationText\":\"1 large\",\"gramWeight\":182.0}]}";
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, body) -> searchResponse, url -> detailsResponse);

        IngredientNutritionData nutrition = dataAccess
                .findNutritionWithPortions("Tomatoes", Set.of("pc"))
                .orElseThrow();

        assertEquals(123.0,
                nutrition.getPortionWeightG("pc").orElseThrow(), TOLERANCE);
    }

    @Test
    void testSearchPortionAvoidsUnnecessaryFoodDetailsRequest() {
        String response = "{\"foods\":[{\"fdcId\":93,"
                + "\"description\":\"Flour, raw\","
                + "\"dataType\":\"Foundation\","
                + "\"foodMeasures\":[{\"amount\":1,"
                + "\"measureUnitName\":\"cup\",\"gramWeight\":120}],"
                + "\"foodNutrients\":["
                + completeNutrients(364.0, 10.0, 76.0, 1.0) + "]}]}";
        AtomicInteger detailRequests = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, body) -> response, url -> {
                    detailRequests.incrementAndGet();
                    return "{}";
                });

        IngredientNutritionData nutrition = dataAccess
                .findNutritionWithPortions("Flour", Set.of("cup"))
                .orElseThrow();

        assertEquals(120.0,
                nutrition.getPortionWeightG("cup").orElseThrow(), TOLERANCE);
        assertEquals(0, detailRequests.get());
    }

    @Test
    void testSeasoningClassificationComesFromUsdaFoodCategory() {
        String response = "{\"foods\":[{\"fdcId\":94,"
                + "\"description\":\"Pepper, black, raw\","
                + "\"dataType\":\"Foundation\","
                + "\"foodCategory\":\"Spices and Herbs\","
                + "\"foodMeasures\":[{\"amount\":1,"
                + "\"measureUnitName\":\"tsp\",\"gramWeight\":2.3}],"
                + "\"foodNutrients\":["
                + completeNutrients(251.0, 10.4, 64.0, 3.3) + "]}]}";
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        assertTrue(dataAccess.findNutrition("Pepper").orElseThrow().isSeasoning());
        NutritionDataAccessInterface lookup = dataAccess;
        IngredientNutritionData seasoning = lookup.findSeasoningWithPortions(
                "Pepper", Set.of("tsp")).orElseThrow();
        assertTrue(seasoning.isSeasoning());
        assertEquals(2.3, seasoning.getPortionWeightG("tsp").orElseThrow(),
                TOLERANCE);
    }

    @Test
    void testSpecializedSeasoningLookupCanRejectAnOrdinaryMatch() {
        String response = foods(food(96, "Onions, raw", "Foundation",
                completeNutrients(40.0, 1.1, 9.34, 0.1)));
        NutritionDataAccessInterface lookup =
                new UsdaNutritionDataAccess("key", url -> response);

        assertFalse(lookup.findNutrition("Onion").orElseThrow().isSeasoning());
        assertTrue(lookup.findSeasoningWithPortions("Onion", Set.of("tsp"))
                .isEmpty());
        assertTrue(lookup.findNutrition("Onion").isPresent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http", "timeout", "malformed", "invalid-shape"})
    void testFailedPortionDetailsPreserveVerifiedDataAndCanBeRetried(String failure) {
        String searchResponse = "{\"foods\":[{\"fdcId\":97,"
                + "\"description\":\"Flour, raw\",\"dataType\":\"Foundation\","
                + "\"foodMeasures\":[{\"amount\":1,\"measureUnitName\":\"cup\",\"gramWeight\":120}],"
                + "\"foodNutrients\":[" + completeNutrients(364.0, 10.0, 76.0, 1.0) + "]}]}";
        AtomicInteger searches = new AtomicInteger();
        AtomicInteger details = new AtomicInteger();
        NutritionDataAccessInterface lookup = new UsdaNutritionDataAccess("key", (url, body) -> {
            searches.incrementAndGet();
            return searchResponse;
        }, url -> {
            if (details.incrementAndGet() > 1) {
                return "{\"foodPortions\":[{\"disseminationText\":\"1 tsp\",\"gramWeight\":3}]}";
            }
            switch (failure) {
                case "http":
                    throw new IOException("Details unavailable");
                case "timeout":
                    throw new HttpTimeoutException("Details timed out");
                case "malformed":
                    return "invalid JSON";
                default:
                    return "{\"foodPortions\":{}}";
            }
        });

        IngredientNutritionData partial = lookup.findNutritionWithPortions(
                "Flour", Set.of("cup", "tsp")).orElseThrow();
        assertTrue(partial.isPortionLookupFailed());
        assertEquals(364.0, partial.getCaloriesKcalPer100g(), TOLERANCE);
        assertEquals(120.0, partial.getPortionWeightG("cup").orElseThrow());
        assertTrue(partial.getPortionWeightG("tsp").isEmpty());
        assertEquals(Optional.of("fdc:97"), partial.getSelectedFoodIdentity());
        assertFalse(lookup.findNutrition("flour").orElseThrow().isPortionLookupFailed());

        IngredientNutritionData retried = lookup.findNutritionWithPortions(
                "Flour", Set.of("cup", "tsp")).orElseThrow();
        assertFalse(retried.isPortionLookupFailed());
        assertEquals(3.0, retried.getPortionWeightG("tsp").orElseThrow());
        assertEquals(partial.getSelectedFoodIdentity(), retried.getSelectedFoodIdentity());
        lookup.findNutritionWithPortions("Flour", Set.of("cup", "tsp"));
        assertEquals(1, searches.get());
        assertEquals(2, details.get());
    }

    @Test
    void testFailedEquivalentDetailsKeepThePrimaryPortionsAndRetryOnlyTheFailure() {
        String response = foods(food(97, "Flour, raw", "Foundation",
                completeNutrients(364.0, 10.0, 76.0, 1.0)),
                food(98, "Flour, raw", "SR Legacy",
                        completeNutrients(350.0, 9.0, 70.0, 1.0)));
        AtomicInteger primary = new AtomicInteger();
        AtomicInteger equivalent = new AtomicInteger();
        NutritionDataAccessInterface lookup = new UsdaNutritionDataAccess(
                "key", (url, body) -> response, url -> {
            if (url.contains("/97?")) {
                primary.incrementAndGet();
                return "{\"foodPortions\":[{\"disseminationText\":\"1 cup\",\"gramWeight\":120}]}";
            }
            if (equivalent.incrementAndGet() == 1) {
                throw new IOException("Equivalent details unavailable");
            }
            return "{\"foodPortions\":[{\"disseminationText\":\"1 tsp\",\"gramWeight\":3}]}";
        });

        IngredientNutritionData partial = lookup.findNutritionWithPortions(
                "flour", Set.of("cup", "tsp")).orElseThrow();
        assertTrue(partial.isPortionLookupFailed());
        assertEquals(120.0, partial.getPortionWeightG("cup").orElseThrow());
        assertTrue(partial.getPortionWeightG("tsp").isEmpty());

        IngredientNutritionData retried = lookup.findNutritionWithPortions(
                "flour", Set.of("cup", "tsp")).orElseThrow();
        assertFalse(retried.isPortionLookupFailed());
        assertEquals(120.0, retried.getPortionWeightG("cup").orElseThrow());
        assertEquals(3.0, retried.getPortionWeightG("tsp").orElseThrow());
        assertEquals(Optional.of("fdc:97"), retried.getSelectedFoodIdentity());
        assertEquals(1, primary.get());
        assertEquals(2, equivalent.get());
    }

    @Test
    void testRecipePortionLookupUsesKnownServingsWithoutCallingUsda() {
        IngredientWeightLookup references = new UsdaNutritionDataAccess(
                "key", url -> {
                    throw new AssertionError("Reference lookup should stay local");
                });
        Ingredient lime = new Ingredient("Lime", null, "to serve");

        assertTrue(references.findRecipePortion("themealdb-53211", lime, null)
                .isEmpty());
        Ingredient result = references.findRecipePortion("themealdb-53211", lime, 3)
                .orElseThrow();
        assertEquals("raw lime juice", result.getName());
        assertEquals(16.5, result.getQuantity(), TOLERANCE);
        assertEquals("g", result.getUnit());
    }

    @Test
    void testRawOnionIsPreferredOverDriedAndPowderedOnion() {
        String response = foods(
                food(2438059, "ONION", "Branded",
                        completeNutrients(289.0, 10.9, 59.4, 0.78)),
                food(1, "Onions, dehydrated flakes", "SR Legacy",
                        completeNutrients(349.0, 8.9, 83.3, 0.5)),
                food(2, "Spices, onion powder", "SR Legacy",
                        completeNutrients(341.0, 10.4, 79.1, 1.0)),
                food(170000, "Onions, raw", "SR Legacy",
                        completeNutrients(40.0, 1.1, 9.34, 0.1))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Onion").orElseThrow();

        assertEquals(40.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertEquals(1.1, nutrition.getProteinGPer100g(), TOLERANCE);
        assertEquals(9.34, nutrition.getCarbohydratesGPer100g(), TOLERANCE);
        assertEquals(0.1, nutrition.getFatGPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("Onions, raw"));
        assertTrue(nutrition.getNote().contains("FDC ID 170000"));
    }

    @Test
    void testGenericButterAcceptsDairyButterAndRejectsPeanutButter() {
        String response = foods(
                food(10, "Peanut butter, smooth", "Foundation",
                        completeNutrients(598.0, 22.2, 22.3, 51.4)),
                food(11, "Butter, NFS", "Survey (FNDDS)",
                        completeNutrients(717.0, 0.85, 0.06, 81.1)),
                food(1932883, "BUTTER", "Branded",
                        completeNutrients(714.0, 0.0, 0.0, 78.6))
        );
        AtomicInteger requestCount = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", url -> {
            requestCount.incrementAndGet();
            return response;
        });

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Butter").orElseThrow();

        assertEquals(717.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("FDC ID 11"));
        assertFalse(nutrition.getNote().contains("Peanut butter"));
        assertEquals(1, requestCount.get());
    }

    @Test
    void testGenericOliveOilPrefersSurveyFoodOverBrandedResults() {
        String response = foods(
                food(2073857, "OLIVE OIL", "Branded",
                        completeNutrients(429.0, 0.0, 7.14, 42.9)),
                food(2710186, "Olive oil", "Survey (FNDDS)",
                        completeNutrients(900.0, 0.0, 0.0, 100.0)),
                food(20, "Olive oil dressing, creamy", "Branded",
                        completeNutrients(250.0, 1.0, 12.0, 22.0))
        );
        AtomicInteger requestCount = new AtomicInteger();
        AtomicReference<String> requestedBody = new AtomicReference<>();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, requestBody) -> {
            requestCount.incrementAndGet();
            requestedBody.set(requestBody);
            return response;
        });

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Olive oil").orElseThrow();

        assertEquals(900.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("FDC ID 2710186"));
        assertEquals(1, requestCount.get());
        assertEquals("olive oil",
                new JSONObject(requestedBody.get()).getString("query"));
    }

    @Test
    void testFilteredVegetableOilResponseSelectsSurveyFood() {
        String response = foods(
                food(2710180, "Vegetable oil, NFS", "Survey (FNDDS)",
                        completeNutrients(884.0, 0.0, 0.0, 100.0))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Vegetable oil").orElseThrow();

        assertEquals(884.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("Vegetable oil, NFS"));
        assertTrue(nutrition.getNote().contains("FDC ID 2710180"));
    }

    @Test
    void testBasicChickenBreastAcceptsUsdaNamingVariation() {
        String response = foods(
                food(29, "Lunchmeat, chicken breast, sliced", "SR Legacy",
                        completeNutrients(124.0, 19.0, 2.0, 4.0)),
                food(30, "Chicken breast patty, breaded and fried", "Survey (FNDDS)",
                        completeNutrients(260.0, 15.0, 18.0, 14.0)),
                food(31, "Chicken, broilers or fryers, breast, meat only, raw",
                        "Foundation", completeNutrients(120.0, 22.5, 0.0, 2.6))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Chicken breast").orElseThrow();

        assertEquals(120.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("meat only, raw"));
        assertTrue(nutrition.getNote().contains("FDC ID 31"));
    }

    @Test
    void testGenericChickenRejectsCompositeDishAndSelectsBasicFood() {
        String response = foods(
                food(2708589, "Chimichanga, chicken", "Survey (FNDDS)",
                        completeNutrients(304.0, 12.5, 25.76, 16.42)),
                food(171052, "Chicken, broilers or fryers, meat only, raw",
                        "SR Legacy", completeNutrients(119.0, 21.39, 0.0, 3.08))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Chicken").orElseThrow();

        assertEquals(119.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertEquals(0.0, nutrition.getCarbohydratesGPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("meat only, raw"));
        assertTrue(nutrition.getNote().contains("FDC ID 171052"));
    }

    @Test
    void testGenericChickenDoesNotFallBackToCompositeDish() {
        String response = foods(
                food(2708589, "Chimichanga, chicken", "Survey (FNDDS)",
                        completeNutrients(304.0, 12.5, 25.76, 16.42))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        assertTrue(dataAccess.findNutrition("Chicken").isEmpty());
    }

    @Test
    void testExplicitCookedChickenBreastPrefersCookedPreparation() {
        String response = foods(
                food(60, "Chicken, broilers or fryers, breast, meat only, raw",
                        "Foundation", completeNutrients(120.0, 22.5, 0.0, 2.6)),
                food(61, "Chicken, broilers or fryers, breast, meat only, cooked, roasted",
                        "SR Legacy", completeNutrients(165.0, 31.0, 0.0, 3.6))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Cooked chicken breast").orElseThrow();

        assertEquals(165.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("cooked, roasted"));
        assertTrue(nutrition.getNote().contains("FDC ID 61"));
    }

    @Test
    void testBrandedFoodIsNotUsedAsABasicIngredientMatch() {
        String response = foods(
                food(2187885, "CHICKEN BREAST", "Branded",
                        completeNutrients(165.0, 20.4, 1.06, 8.1)),
                food(32, "Chicken breast patty, breaded and fried", "Survey (FNDDS)",
                        completeNutrients(260.0, 15.0, 18.0, 14.0))
        );
        AtomicInteger requestCount = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", url -> {
            requestCount.incrementAndGet();
            return response;
        });

        assertTrue(dataAccess.findNutrition("Chicken breast").isEmpty());
        assertEquals(2, requestCount.get());
    }

    @Test
    void testLegitimateReorderedOliveOilDescriptionIsAccepted() {
        String response = foods(
                food(171413, "Oil, olive, salad or cooking", "SR Legacy",
                        completeNutrients(884.0, 0.0, 0.0, 100.0))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Olive oil").orElseThrow();

        assertEquals(884.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("FDC ID 171413"));
    }

    @Test
    void testExplicitProcessedPreparationIsRetained() {
        String response = foods(
                food(40, "Onions, raw", "Foundation",
                        completeNutrients(40.0, 1.1, 9.34, 0.1)),
                food(41, "Spices, onion powder", "SR Legacy",
                        completeNutrients(341.0, 10.4, 79.1, 1.0))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Onion powder").orElseThrow();

        assertEquals(341.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("Spices, onion powder"));
        assertTrue(nutrition.getNote().contains("FDC ID 41"));
    }

    @Test
    void testNoSuitableBasicMatchReturnsEmpty() {
        String response = foods(
                food(50, "Spices, onion powder", "SR Legacy",
                        completeNutrients(341.0, 10.4, 79.1, 1.0)),
                food(51, "Onion rings, breaded, fried", "Survey (FNDDS)",
                        completeNutrients(332.0, 4.5, 31.0, 22.0)),
                food(52, "Bread, onion", "Survey (FNDDS)",
                        completeNutrients(238.0, 8.81, 44.32, 2.95))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        assertTrue(dataAccess.findNutrition("Onion").isEmpty());
    }

    @Test
    void testCompleteUnrelatedProductDoesNotOutrankCorrectIncompleteFood() {
        String response = foods(
                food(70, "Bread, onion", "Survey (FNDDS)",
                        completeNutrients(238.0, 8.81, 44.32, 2.95)),
                food(71, "Onions, raw", "SR Legacy",
                        nutrient(1008, "KCAL", 40.0) + ","
                                + nutrient(1003, "G", 1.1))
        );
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Onion").orElseThrow();

        assertEquals(40.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertEquals(1.1, nutrition.getProteinGPer100g(), TOLERANCE);
        assertNull(nutrition.getCarbohydratesGPer100g());
        assertNull(nutrition.getFatGPer100g());
        assertTrue(nutrition.getNote().contains("FDC ID 71"));
    }

    @Test
    void testNoMatchingFoodReturnsEmpty() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> "{\"foods\":[]}");

        assertTrue(dataAccess.findNutrition("unmatched ingredient").isEmpty());
    }

    @Test
    void testMalformedResponseFailsClearly() {
        AtomicInteger requests = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess("key", url ->
                requests.incrementAndGet() == 1 ? "{\"unexpected\":[]}"
                        : foods(food(1, "Rice", "Foundation",
                                completeNutrients(100.0, 10.0, 20.0, 5.0))));

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> dataAccess.findNutrition("rice"));
        assertTrue(exception.getMessage().contains("invalid response"));
        assertTrue(dataAccess.findNutrition("rice").isPresent());
        assertEquals(2, requests.get());
    }

    @Test
    void testNetworkFailureFailsClearly() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> {
                    throw new IOException("offline");
                });

        UncheckedIOException exception = assertThrows(
                UncheckedIOException.class,
                () -> dataAccess.findNutrition("rice"));
        assertEquals("offline", exception.getCause().getMessage());
    }

    @Test
    void testSearchHttpFailurePropagatesClearly() {
        AtomicInteger requestCount = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", url -> {
            requestCount.incrementAndGet();
            throw new IOException("search unavailable");
        });

        UncheckedIOException exception = assertThrows(
                UncheckedIOException.class,
                () -> dataAccess.findNutrition("Chicken breast"));

        assertEquals("search unavailable", exception.getCause().getMessage());
        assertEquals(1, requestCount.get());
    }

    @Test
    void testFailedLookupCanBeRetried() {
        AtomicInteger requestCount = new AtomicInteger();
        String response = "{\"foods\":[{\"description\":\"Onions, raw\","
                + "\"foodNutrients\":[" + nutrient(1008, "KCAL", 40.0) + "]}]}";
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> {
                    if (requestCount.incrementAndGet() == 1) {
                        throw new IOException("temporary failure");
                    }
                    return response;
                });

        assertThrows(UncheckedIOException.class,
                () -> dataAccess.findNutrition("onion"));
        assertTrue(dataAccess.findNutrition("onion").isPresent());
        assertEquals(2, requestCount.get());
    }

    @Test
    void testHttpFailureFailsClearly() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> {
                    throw new IOException("USDA FoodData Central returned status 503.");
                });

        UncheckedIOException exception = assertThrows(
                UncheckedIOException.class,
                () -> dataAccess.findNutrition("rice"));
        assertTrue(exception.getCause().getMessage().contains("status 503"));
    }

    @Test
    void testClientAndRateLimitStatusesPropagateClearly() {
        for (int status : new int[]{400, 401, 403, 429}) {
            UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                    "key", url -> {
                throw new IOException(
                        "USDA FoodData Central returned status " + status + ".");
            });

            UncheckedIOException exception = assertThrows(
                    UncheckedIOException.class,
                    () -> dataAccess.findNutrition("rice"));

            assertTrue(exception.getCause().getMessage().contains(
                    "status " + status));
        }
    }

    @Test
    void testMissingApiKeyFailsClearly() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess(" ", url -> "{\"foods\":[]}");

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> dataAccess.findNutrition("rice"));
        assertTrue(exception.getMessage().contains("USDA_API_KEY"));
    }

    @Test
    void testRepeatedIngredientUsesCachedResult() {
        AtomicInteger requestCount = new AtomicInteger();
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> {
                    requestCount.incrementAndGet();
                    return "{\"foods\":[]}";
                });

        dataAccess.findNutrition("Rice");
        dataAccess.findNutrition(" rice ");

        assertEquals(2, requestCount.get());
    }

    @Test
    void testUnicodeAccentsAreNormalizedForSearchAndCache() {
        AtomicInteger requestCount = new AtomicInteger();
        AtomicReference<String> requestedQuery = new AtomicReference<>();
        String response = foods(
                food(77, "Gruyere, raw", "Foundation",
                        completeNutrients(413.0, 29.8, 0.4, 32.3)));
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess(
                "key", (url, requestBody) -> {
                    requestCount.incrementAndGet();
                    requestedQuery.set(new JSONObject(requestBody).getString("query"));
                    return response;
                });

        assertTrue(dataAccess.findNutrition("Gruyère").isPresent());
        assertTrue(dataAccess.findNutrition("Gruyere").isPresent());

        assertEquals("gruyere", requestedQuery.get());
        assertEquals(1, requestCount.get());
    }

    @Test
    void testLeadingCategoryDescriptionCanMatchGruyere() {
        String response = foods(
                food(78, "Cheese, Gruyere", "SR Legacy",
                        completeNutrients(413.0, 29.8, 0.4, 32.3)),
                food(79, "Cheese, Gruyere", "Survey (FNDDS)",
                        completeNutrients(413.0, 29.8, 0.4, 32.3)));
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> response);

        IngredientNutritionData nutrition =
                dataAccess.findNutrition("Gruyère").orElseThrow();

        assertEquals(413.0, nutrition.getCaloriesKcalPer100g(), TOLERANCE);
        assertTrue(nutrition.getNote().contains("Cheese, Gruyere"));
        assertTrue(nutrition.getNote().contains("FDC ID 78"));
    }

    @Test
    void testConcurrentIngredientRequestsShareOneCachedLookup() throws Exception {
        AtomicInteger requestCount = new AtomicInteger();
        CountDownLatch requestStarted = new CountDownLatch(1);
        CountDownLatch releaseRequest = new CountDownLatch(1);
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> {
                    requestCount.incrementAndGet();
                    requestStarted.countDown();
                    try {
                        releaseRequest.await(2, TimeUnit.SECONDS);
                    }
                    catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        throw new IOException("interrupted", exception);
                    }
                    return "{\"foods\":[]}";
                });
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Optional<IngredientNutritionData>> first =
                    executor.submit(() -> dataAccess.findNutrition("Rice"));
            assertTrue(requestStarted.await(2, TimeUnit.SECONDS));
            Future<Optional<IngredientNutritionData>> second =
                    executor.submit(() -> dataAccess.findNutrition(" rice "));
            releaseRequest.countDown();

            assertTrue(first.get(2, TimeUnit.SECONDS).isEmpty());
            assertTrue(second.get(2, TimeUnit.SECONDS).isEmpty());
            assertEquals(2, requestCount.get());
        }
        finally {
            releaseRequest.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void testIngredientSpecificReferenceWeights() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> "{\"foods\":[]}");

        assertEstimatedWeight(dataAccess,
                new Ingredient("Yellow Onion", 1.0, "piece"), 110.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Onion", 1.0, "medium"), 110.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Olive Oil", 1.0, "tbsp"), 13.5);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Extra-Virgin Olive Oil", 2.0, "tbsp"), 27.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Olive Oil", 2.0, "teaspoons"), 9.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Butter", 1.0, "tablespoon"), 14.2);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Unsalted Butter", 0.5, "cup"), 113.6);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Garlic", 3.0, "clove"), 9.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Ginger", 1.0, "tbsp"), 6.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Soy Sauce", 2.0, "tbsp"), 32.0);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Granulated Sugar", 2.0, "tsp"), 8.4);
        assertEstimatedWeight(dataAccess,
                new Ingredient("Vegetable Oil", 1.0 / 3.0, "cup"), 218.0 / 3.0);
    }

    @Test
    void testUnsupportedReferenceWeightsRemainUnavailable() {
        UsdaNutritionDataAccess dataAccess =
                new UsdaNutritionDataAccess("key", url -> "{\"foods\":[]}");

        assertTrue(dataAccess.estimateWeightInGrams(
                new Ingredient("Flour", 1.0, "cup"), Optional.empty()).isEmpty());
        assertTrue(dataAccess.estimateWeightInGrams(
                new Ingredient("Garlic", 1.0, "piece"), Optional.empty()).isEmpty());
        assertTrue(dataAccess.estimateWeightInGrams(
                new Ingredient("Lemon", 1.0, "cup"), Optional.empty()).isEmpty());
        assertTrue(dataAccess.estimateWeightInGrams(
                new Ingredient("Olive Oil", 1.0, "piece"), Optional.empty()).isEmpty());
    }

    private static void assertEstimatedWeight(UsdaNutritionDataAccess dataAccess,
                                              Ingredient ingredient,
                                              double expectedGrams) {
        assertEquals(expectedGrams,
                dataAccess.estimateWeightInGrams(ingredient, Optional.empty())
                        .orElseThrow(), TOLERANCE);
    }

    private static String nutrient(int nutrientId, String unit, double value) {
        return "{\"nutrientId\":" + nutrientId
                + ",\"unitName\":\"" + unit
                + "\",\"value\":" + value + "}";
    }

    private static String completeNutrients(double calories, double protein,
                                            double carbohydrates, double fat) {
        return nutrient(1008, "KCAL", calories) + ","
                + nutrient(1003, "G", protein) + ","
                + nutrient(1005, "G", carbohydrates) + ","
                + nutrient(1004, "G", fat);
    }

    private static String food(long fdcId, String description, String dataType,
                               String nutrients) {
        return "{\"fdcId\":" + fdcId
                + ",\"description\":\"" + description
                + "\",\"dataType\":\"" + dataType
                + "\",\"foodNutrients\":[" + nutrients + "]}";
    }

    private static String foods(String... foods) {
        return "{\"foods\":[" + String.join(",", foods) + "]}";
    }

}
