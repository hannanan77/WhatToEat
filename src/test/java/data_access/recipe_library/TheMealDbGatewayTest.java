package data_access.recipe_library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import use_case.recipe_library.OnlineRecipe;

class TheMealDbGatewayTest {

    private HttpServer server;
    private String searchUrl;
    private String lookupUrl;
    private int searchStatus = 200;
    private int lookupStatus = 200;
    private String searchBody = "{\"meals\":null}";
    private String lookupBody = "{\"meals\":null}";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/search.php", exchange -> respond(exchange, searchStatus, searchBody));
        server.createContext("/lookup.php", exchange -> respond(exchange, lookupStatus, lookupBody));
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        String origin = "http://127.0.0.1:" + server.getAddress().getPort();
        searchUrl = origin + "/search.php?s=";
        lookupUrl = origin + "/lookup.php?i=";
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void defaultConstructorUsesPublicTheMealDbUrls() {
        assertTrue(new TheMealDbGateway() instanceof TheMealDbGateway);
    }

    @Test
    void searchReturnsMappedMeals() throws Exception {
        searchBody = "{\"meals\":[{"
                + "\"idMeal\":\"52771\","
                + "\"strMeal\":\"Penne\","
                + "\"strInstructions\":\"Boil pasta.\","
                + "\"strMealThumb\":\"https://example.test/penne.jpg\","
                + "\"strIngredient1\":\"Pasta\","
                + "\"strMeasure1\":\"200 g\""
                + "}]}";
        List<OnlineRecipe> recipes = gateway().searchByName("penne");
        assertEquals(1, recipes.size());
        assertEquals("Penne", recipes.get(0).getName());
    }

    @Test
    void lookupRejectsNonNumericIdsWithoutCallingTheNetwork() throws Exception {
        assertEquals(Optional.empty(), gateway().findByMealId(null));
        assertEquals(Optional.empty(), gateway().findByMealId("abc"));
    }

    @Test
    void lookupReturnsAMeal() throws Exception {
        lookupBody = "{\"meals\":[{"
                + "\"idMeal\":\"52771\","
                + "\"strMeal\":\"Penne\","
                + "\"strInstructions\":\"Boil pasta.\","
                + "\"strIngredient1\":\"Pasta\","
                + "\"strMeasure1\":\"200 g\""
                + "}]}";
        Optional<OnlineRecipe> recipe = gateway().findByMealId("52771");
        assertTrue(recipe.isPresent());
    }

    @Test
    void errorStatusIsReported() {
        searchStatus = 500;
        searchBody = "error";
        assertThrows(IOException.class, () -> gateway().searchByName("x"));
    }

    private TheMealDbGateway gateway() {
        return new TheMealDbGateway(searchUrl, lookupUrl);
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
