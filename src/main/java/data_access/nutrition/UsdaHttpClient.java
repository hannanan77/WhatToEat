package data_access.nutrition;

import static java.net.HttpURLConnection.HTTP_FORBIDDEN;
import static java.net.HttpURLConnection.HTTP_OK;
import static java.net.HttpURLConnection.HTTP_UNAUTHORIZED;

import entity.Ingredient;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import use_case.view_nutrition.NutritionAccessException;

/** Builds USDA requests and sends them through the configured transport. */
final class UsdaHttpClient {

    /** Direct USDA search endpoint. */
    static final String SEARCH_URL =
            "https://api.nal.usda.gov/fdc/v1/foods/search";
    /** Direct USDA detail endpoint, before the FDC ID. */
    static final String FOOD_DETAILS_URL =
            "https://api.nal.usda.gov/fdc/v1/food/";
    /** Production keyless proxy. */
    private static final String DEFAULT_PROXY_URL =
            "https://whattoeat-usda.1467629578.workers.dev";
    /** Production connection timeout. */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(8);
    /** Production timeout for each request. */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);
    /** Shared network client for USDA and proxy requests. */
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT).build();
    /** Search cap applied to each request. */
    private static final int SEARCH_RESULT_LIMIT = 20;
    /** USDA data types used for basic foods. */
    private static final List<String> SEARCH_DATA_TYPES = List.of(
            "Foundation", "SR Legacy", "Survey (FNDDS)");

    /** Credential for direct USDA requests. */
    private final String apiKey;
    /** Base URL for keyless requests. */
    private final String proxyUrl;
    /** Sends search requests. */
    private final SearchGateway searchGateway;
    /** Sends detail requests. */
    private final DetailGateway detailGateway;

    UsdaHttpClient(
            final String key, final String proxy,
            final SearchGateway search, final DetailGateway details) {
        this.apiKey = key == null || key.isBlank() ? null : key.trim();
        this.proxyUrl = proxy == null || proxy.isBlank()
                ? null : proxy.trim().replaceFirst("/+$", "");
        this.searchGateway = search;
        this.detailGateway = details;
    }

    static UsdaHttpClient forProxy(final String override) {
        return new UsdaHttpClient(null, proxyBaseUrl(override),
                UsdaHttpClient::post, UsdaHttpClient::get);
    }

    static String proxyBaseUrl(final String override) {
        return override == null || override.isBlank()
                ? DEFAULT_PROXY_URL : override;
    }

    void requireConfiguration() {
        if (apiKey == null && proxyUrl == null) {
            throw new IllegalStateException(
                    "Set USDA_API_KEY or USDA_PROXY_URL before requesting "
                            + "nutrition data.");
        }
    }

    String search(final String ingredientName) throws IOException {
        final String url = proxyUrl == null ? SEARCH_URL + apiKeyQuery()
                : proxyUrl + "/fdc/v1/foods/search";
        final JSONArray dataTypes = new JSONArray();
        for (String dataType : SEARCH_DATA_TYPES) {
            dataTypes.put(dataType);
        }
        final String body = new JSONObject()
                .put("query", Ingredient.foodNameKey(ingredientName))
                .put("pageSize", SEARCH_RESULT_LIMIT)
                .put("dataType", dataTypes)
                .toString();
        return searchGateway.post(url, body);
    }

    String details(final long fdcId) throws IOException {
        final String url = proxyUrl == null
                ? FOOD_DETAILS_URL + fdcId + apiKeyQuery()
                : proxyUrl + "/fdc/v1/food/" + fdcId;
        return detailGateway.get(url);
    }

    private String apiKeyQuery() {
        return "?api_key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8);
    }

    static String post(final String url, final String body) throws IOException {
        return post(url, body, REQUEST_TIMEOUT);
    }

    static String post(
            final String url, final String body, final Duration timeout)
            throws IOException {
        final HttpRequest request = request(url, timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        body, StandardCharsets.UTF_8))
                .build();
        final String response = send(request);
        return response.endsWith("\n") ? response : response + "\n";
    }

    static String get(final String url) throws IOException {
        return send(request(url, REQUEST_TIMEOUT).GET().build());
    }

    private static HttpRequest.Builder request(
            final String url, final Duration timeout) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Accept", "application/json");
    }

    private static String send(final HttpRequest request) throws IOException {
        try {
            final HttpResponse<String> response = HTTP_CLIENT.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            final int status = response.statusCode();
            if (status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN) {
                throw new NutritionAccessException();
            }
            if (status != HTTP_OK) {
                throw new IOException("USDA FoodData Central returned status "
                        + status + ".");
            }
            return response.body();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException(
                    "USDA FoodData Central request was interrupted.",
                    exception);
        }
    }

    /** HTTP seam for searches with a JSON body. */
    @FunctionalInterface
    interface SearchGateway {
        /**
         * Sends a search request.
         *
         * @param url selected USDA or proxy endpoint
         * @param requestBody USDA search JSON
         * @return response body
         * @throws IOException if the HTTP request fails
         */
        String post(String url, String requestBody) throws IOException;
    }

    /** HTTP seam for fetching selected-food details. */
    @FunctionalInterface
    interface DetailGateway {
        /**
         * Fetches the details of a food.
         *
         * @param url selected USDA or proxy endpoint
         * @return response body
         * @throws IOException if the HTTP request fails
         */
        String get(String url) throws IOException;
    }
}
