package data_access.nutrition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import use_case.view_nutrition.IngredientNutritionData;
import use_case.view_nutrition.NutritionAccessException;

class UsdaHttpClientTest {

    @Test
    void defaultsToTheKeylessWorkerWhenTheOverrideIsAbsentOrBlank() {
        String worker = "https://whattoeat-usda.1467629578.workers.dev";
        assertEquals(worker, UsdaHttpClient.proxyBaseUrl(null));
        assertEquals(worker, UsdaHttpClient.proxyBaseUrl(" "));
    }

    @Test
    void directRequestsEncodeTheCredentialAndKeepTheUsdaPaths() throws Exception {
        AtomicReference<String> searchUrl = new AtomicReference<>();
        AtomicReference<String> detailsUrl = new AtomicReference<>();
        UsdaHttpClient client = new UsdaHttpClient(" demo +/? ", "  ", (url, body) -> {
            searchUrl.set(url);
            return "{}";
        }, url -> {
            detailsUrl.set(url);
            return "{}";
        });

        client.requireConfiguration();
        client.search("Rice");
        client.details(11L);

        String query = "?api_key=demo+%2B%2F%3F";
        assertEquals(UsdaHttpClient.SEARCH_URL + query, searchUrl.get());
        assertEquals(UsdaHttpClient.FOOD_DETAILS_URL + "11" + query, detailsUrl.get());
    }

    @Test
    void configuredProductionAdapterUsesTheProxyWithoutAnApiKey() throws Exception {
        AtomicInteger searches = new AtomicInteger();
        AtomicInteger details = new AtomicInteger();
        AtomicReference<String> searchRequest = new AtomicReference<>();
        AtomicReference<String> detailRequest = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        HttpServer server = localServer();
        server.createContext("/stub/fdc/v1/foods/search", exchange -> {
            searches.incrementAndGet();
            searchRequest.set(requestSummary(exchange));
            body.set(new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"foods\":[{\"fdcId\":90,"
                    + "\"description\":\"Carrots, raw\",\"dataType\":\"Foundation\","
                    + "\"foodNutrients\":[{\"nutrientId\":1008,\"unitName\":\"KCAL\",\"value\":41},"
                    + "{\"nutrientId\":1003,\"unitName\":\"G\",\"value\":1},"
                    + "{\"nutrientId\":1005,\"unitName\":\"G\",\"value\":10},"
                    + "{\"nutrientId\":1004,\"unitName\":\"G\",\"value\":0.2}]}]}\n");
        });
        server.createContext("/stub/fdc/v1/food/90", exchange -> {
            details.incrementAndGet();
            detailRequest.set(requestSummary(exchange));
            respond(exchange, 200, "{\"description\":\"Carrots, raw\",\"foodPortions\":["
                    + "{\"disseminationText\":\"1 regular carrot\",\"gramWeight\":61}]}");
        });
        server.start();
        Process process = null;
        try {
            String javaCommand = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            String classpath = System.getProperty("surefire.test.class.path",
                    System.getProperty("java.class.path"));
            ProcessBuilder probe = new ProcessBuilder(javaCommand, "-cp", classpath,
                    UsdaHttpClientTest.class.getName());
            probe.redirectErrorStream(true);
            probe.environment().remove("USDA_API_KEY");
            probe.environment().put("USDA_PROXY_URL", "  " + url(server) + "/stub///  ");
            process = probe.start();
            assertTrue(process.waitFor(20, TimeUnit.SECONDS), "Keyless DAO probe timed out");
            String diagnostics = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            assertEquals(0, process.exitValue(), diagnostics);

            assertEquals("POST /stub/fdc/v1/foods/search application/json application/json",
                    searchRequest.get());
            assertEquals("GET /stub/fdc/v1/food/90 application/json null", detailRequest.get());
            JSONObject query = new JSONObject(body.get());
            assertEquals("carrots", query.getString("query"));
            assertEquals(20, query.getInt("pageSize"));
            assertEquals(List.of("Foundation", "SR Legacy", "Survey (FNDDS)"),
                    query.getJSONArray("dataType").toList());
            assertEquals(1, searches.get());
            assertEquals(1, details.get());
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            server.stop(0);
        }
    }

    /** Runs the production constructor in a child with test-owned environment variables. */
    public static void main(String[] args) {
        UsdaNutritionDataAccess dataAccess = new UsdaNutritionDataAccess();
        IngredientNutritionData result = dataAccess.findNutritionWithPortions(
                "  cArrots  ", Set.of("pc")).orElseThrow();
        assertEquals(41.0, result.getCaloriesKcalPer100g());
        assertEquals(61.0, result.getPortionWeightG("pc").orElseThrow());
        assertEquals(61.0, dataAccess.findNutritionWithPortions("CARROTS", Set.of("pc"))
                .orElseThrow().getPortionWeightG("pc").orElseThrow());
    }

    @Test
    void transportReportsHttpFailuresAndPreservesInterruption() throws Exception {
        HttpServer server = localServer();
        AtomicInteger searches = new AtomicInteger();
        server.createContext("/fdc/v1/foods/search", exchange -> {
            if (searches.incrementAndGet() == 1) {
                respond(exchange, 503, "{}");
            } else {
                respond(exchange, 200, "{\"foods\":[]}\n");
            }
        });
        server.createContext("/fdc/v1/food/11",
                exchange -> respond(exchange, 503, "{}"));
        server.start();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            UsdaHttpClient proxy = UsdaHttpClient.forProxy(url(server) + "/");
            proxy.requireConfiguration();
            IOException failure = assertThrows(IOException.class,
                    () -> proxy.search("rice"));
            assertTrue(failure.getMessage().contains("status 503"));
            assertEquals("{\"foods\":[]}\n", proxy.search("rice"));
            IOException detailFailure = assertThrows(IOException.class,
                    () -> proxy.details(11L));
            assertTrue(detailFailure.getMessage().contains("status 503"));
            caller.submit(() -> {
                Thread.currentThread().interrupt();
                IOException interrupted = assertThrows(IOException.class,
                        () -> proxy.search("rice"));
                assertInstanceOf(InterruptedException.class, interrupted.getCause());
                assertTrue(Thread.currentThread().isInterrupted());
            }).get(5, TimeUnit.SECONDS);
        } finally {
            caller.shutdownNow();
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403})
    void authenticationFailuresCanBeRetriedOnSearchAndDetails(int status) throws Exception {
        final HttpServer server = localServer();
        final AtomicInteger searches = new AtomicInteger();
        final AtomicInteger details = new AtomicInteger();
        final String denial = "{\"error\":\"Private upstream diagnostic\"}";
        server.createContext("/search", exchange -> {
            if (searches.incrementAndGet() == 1) {
                respond(exchange, status, denial);
            } else {
                respond(exchange, 200, "{\"foods\":[{\"fdcId\":90,"
                        + "\"description\":\"Carrots, raw\",\"dataType\":\"Foundation\","
                        + "\"foodNutrients\":[{\"nutrientId\":1008,"
                        + "\"unitName\":\"KCAL\",\"value\":41},"
                        + "{\"nutrientId\":1003,\"unitName\":\"G\",\"value\":1},"
                        + "{\"nutrientId\":1005,\"unitName\":\"G\",\"value\":10},"
                        + "{\"nutrientId\":1004,\"unitName\":\"G\",\"value\":0.2}]}]}");
            }
        });
        server.createContext("/details", exchange -> {
            if (details.incrementAndGet() == 1) {
                respond(exchange, status, denial);
            } else {
                respond(exchange, 200, "{\"description\":\"Carrots, raw\",\"foodPortions\":[{"
                        + "\"disseminationText\":\"1 regular carrot\",\"gramWeight\":61}]}");
            }
        });
        server.start();
        try {
            final UsdaNutritionDataAccess adapter = new UsdaNutritionDataAccess(
                    "local-test",
                    (ignored, body) -> UsdaHttpClient.post(url(server) + "/search", body),
                    ignored -> UsdaHttpClient.get(url(server) + "/details"));
            final NutritionAccessException rejected = assertThrows(
                    NutritionAccessException.class, () -> adapter.findNutrition("carrots"));
            assertEquals("The nutrition service denied access.", rejected.getMessage());
            assertNull(rejected.getCause());

            final IngredientNutritionData partial = adapter.findNutritionWithPortions(
                    "carrots", Set.of("pc")).orElseThrow();
            assertTrue(partial.isPortionLookupFailed());
            assertEquals(rejected.getMessage(), partial.getPortionLookupIssue());
            assertEquals(41.0, partial.getCaloriesKcalPer100g());
            assertTrue(partial.getPortionWeightG("pc").isEmpty());

            final IngredientNutritionData recovered = adapter.findNutritionWithPortions(
                    "carrots", Set.of("pc")).orElseThrow();
            assertFalse(recovered.isPortionLookupFailed());
            assertNull(recovered.getPortionLookupIssue());
            assertEquals(61.0, recovered.getPortionWeightG("pc").orElseThrow());
            assertEquals(partial.getSelectedFoodIdentity(), recovered.getSelectedFoodIdentity());
            assertEquals(2, searches.get());
            assertEquals(2, details.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void transportTimesOutWhenConnectedServerDoesNotRespond() throws Exception {
        HttpServer server = localServer();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        server.createContext("/waiting", exchange -> {
            entered.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
        try {
            assertThrows(HttpTimeoutException.class, () -> UsdaHttpClient.post(
                    url(server) + "/waiting", "{}", Duration.ofSeconds(1)));
            assertEquals(0, entered.getCount());
        } finally {
            release.countDown();
            server.stop(0);
        }
    }

    private static String requestSummary(HttpExchange exchange) {
        return exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
                + exchange.getRequestHeaders().getFirst("Accept") + " "
                + exchange.getRequestHeaders().getFirst("Content-Type");
    }

    private static HttpServer localServer() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static String url(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void respond(HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream response = exchange.getResponseBody()) {
            response.write(bytes);
        }
    }
}
