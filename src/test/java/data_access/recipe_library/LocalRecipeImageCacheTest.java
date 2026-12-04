package data_access.recipe_library;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

class LocalRecipeImageCacheTest {

    @TempDir
    Path tempDir;

    @Test
    void defaultDirectoryIsUnderTheUserHome() {
        assertTrue(LocalRecipeImageCache.defaultDirectory().toString().contains(".whattoeat"));
    }

    @Test
    void blankUrlsAreIgnoredAndUnreadableFilesFail() throws Exception {
        LocalRecipeImageCache cache = new LocalRecipeImageCache(tempDir);
        assertNull(cache.cache("id", null));
        assertThrows(IOException.class, () -> cache.cache("id", tempDir.resolve("missing.png").toString()));
        Path notImage = tempDir.resolve("notes.png");
        Files.writeString(notImage, "not an image");
        assertThrows(IOException.class, () -> cache.cache("id", notImage.toString()));
        assertThrows(IOException.class, () -> cache.cache("id", "https://127.0.0.1:1/missing.png"));
    }

    @Test
    void downloadsAnHttpImageAndRejectsErrorStatus() throws Exception {
        BufferedImage pixels = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(pixels, "png", bytes);
        byte[] body = bytes.toByteArray();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok.png", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "image/png");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.createContext("/fail.png", exchange -> {
            exchange.sendResponseHeaders(404, 0);
            exchange.close();
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        try {
            String origin = "http://127.0.0.1:" + server.getAddress().getPort();
            LocalRecipeImageCache cache = new LocalRecipeImageCache(tempDir.resolve("images"));
            String cached = cache.cache("themealdb-1", origin + "/ok.png");
            assertNotNull(cached);
            assertTrue(Files.isRegularFile(Path.of(cached)));
            assertThrows(IOException.class, () -> cache.cache("themealdb-2", origin + "/fail.png"));
        }
        finally {
            server.stop(0);
        }
    }
}
