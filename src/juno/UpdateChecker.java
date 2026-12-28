package juno;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import juno.json.Json;

/** Avisa quando há outra versão publicada. */
final class UpdateChecker {
    private static final URI REMOTE = URI.create("https://raw.githubusercontent.com/KillovSky/Juno/main/package.json");
    private static final List<String> KEYS = List.of("version", "build_date", "build_name");

    private UpdateChecker() {}

    static void watch(Duration interval) {
        // Cliente próprio: o da Iris pode estar com a verificação TLS relaxada.
        try (var http = HttpClient.newHttpClient()) {
            while (true) {
                try {
                    check(http);
                } catch (IOException | IllegalArgumentException error) {
                    System.err.println("Não foi possível verificar a versão: " + error.getMessage());
                }
                Thread.sleep(interval);
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private static void check(HttpClient http) throws IOException, InterruptedException {
        var local = Json.parse(Files.readString(Path.of("package.json")));
        var request = HttpRequest.newBuilder(REMOTE).timeout(Duration.ofSeconds(10)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode());
        }
        var published = Json.parse(response.body());
        if (KEYS.stream().anyMatch(key -> !local.get(key).asString().equals(published.get(key).asString()))) {
            System.out.println("Versão publicada: " + published.get("version").asString()
                    + " https://github.com/KillovSky/Juno");
        }
    }
}
