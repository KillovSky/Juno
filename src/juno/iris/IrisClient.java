package juno.iris;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import juno.Config;
import juno.json.Json;

/** Sessão autenticada, guiada pelo catálogo {@code settings/endpoints.json}. */
public final class IrisClient {
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final Config config;
    private final Json catalog;
    private final HttpClient http;
    private String session;

    public IrisClient(Config config, Path catalog) throws IOException, GeneralSecurityException {
        this.config = config;
        this.catalog = Json.parse(Files.readString(catalog));
        // HTTP/1.1: o upgrade h2c padrão do Java é tratado pela Iris como WebSocket.
        var builder = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(15));
        if (!config.verifyTls()) {
            builder.sslContext(trustingContext());
        }
        this.http = builder.build();
    }

    /** Executa uma ação (docs/PARAMETROS.md) e devolve o corpo da resposta. */
    public byte[] api(String name, Map<String, ?> params) throws IOException, InterruptedException {
        var request = prepare(name, params);
        var used = session();
        if (used == null) {
            used = login(null);
        }
        var response = send(request, used);
        if (response.statusCode() == 401) {
            response = send(request, login(used));
        }
        if (response.statusCode() >= 300) {
            var text = new String(response.body(), StandardCharsets.UTF_8);
            throw new IOException(name + ": HTTP " + response.statusCode() + " "
                    + text.substring(0, Math.min(text.length(), 300)));
        }
        return response.body();
    }

    public void reply(Message message, String text) throws IOException, InterruptedException {
        var params = new LinkedHashMap<String, Object>();
        params.put("chatId", message.chatId());
        // Caractere invisível: impede um parceiro de reagir a respostas.
        params.put("text", "\u200B" + text);
        params.put("quotedMsgKey", message.data().get("key"));
        params.put("quotedBody", message.body());
        params.put("senderParticipant", message.senderId());
        api("send", params);
    }

    HttpClient http() {
        return http;
    }

    synchronized String session() {
        return session;
    }

    /** Renova a sessão, a menos que outra thread já tenha substituído {@code stale}. */
    synchronized String login(String stale) throws IOException, InterruptedException {
        if (session != null && !session.equals(stale)) {
            return session;
        }
        if (config.password().isEmpty()) {
            throw new AuthException("defina IRIS_PASSWORD ou iris.password");
        }
        var credentials = Map.of("username", config.username(), "password", config.password());
        var request = HttpRequest.newBuilder(URI.create(config.url() + "/login"))
                .timeout(TIMEOUT)
                .POST(BodyPublishers.ofString(Json.write(credentials)))
                .build();
        var response = http.send(request, BodyHandlers.ofString());
        if (response.statusCode() == 401) {
            throw new AuthException(response.body());
        }
        var fresh = Json.parse(response.body()).get("sessionId");
        if (fresh.isNull()) {
            throw new IOException("Resposta de login inválida: HTTP " + response.statusCode());
        }
        session = fresh.asString();
        return session;
    }

    private record Request(String method, String path, String body) {}

    private Request prepare(String name, Map<String, ?> input) {
        var action = catalog.get(name);
        if (action.isNull()) {
            throw new IllegalArgumentException("Ação desconhecida: " + name);
        }
        var permission = action.get("permission");
        if (!permission.isNull() && !config.allows(permission.asString())) {
            throw new IllegalStateException(
                    "'" + name + "' exige permissions." + permission.asString() + " no config.json");
        }
        var params = new LinkedHashMap<String, Object>(input);
        params.values().removeIf(value -> value == null || value instanceof Json json && json.isNull());
        for (var required : action.get("required").asStrings()) {
            if (!params.containsKey(required)) {
                throw new IllegalArgumentException("'" + name + "' exige: " + required);
            }
        }

        var path = action.get("path").asString();
        for (var key : new ArrayList<>(params.keySet())) {
            var mark = "{" + key + "}";
            if (path.contains(mark)) {
                path = path.replace(mark, encode(params.remove(key)));
            }
        }
        var method = action.get("method").asString();
        if (!method.equals("GET") && !method.equals("DELETE")) {
            return new Request(method, path, Json.write(params));
        }
        if (!params.isEmpty()) {
            path += params.entrySet().stream()
                    .map(entry -> encode(entry.getKey()) + "=" + encode(entry.getValue()))
                    .collect(Collectors.joining("&", "?", ""));
        }
        return new Request(method, path, null);
    }

    private HttpResponse<byte[]> send(Request request, String session) throws IOException, InterruptedException {
        var body = request.body() == null ? BodyPublishers.noBody() : BodyPublishers.ofString(request.body());
        var message = HttpRequest.newBuilder(URI.create(config.url() + request.path()))
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + session)
                .header("Content-Type", "application/json")
                .method(request.method(), body)
                .build();
        return http.send(message, BodyHandlers.ofByteArray());
    }

    private static String encode(Object value) {
        var text = new Json(value).asString();
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static SSLContext trustingContext() throws GeneralSecurityException {
        var trustAll = new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] chain, String type) {}

            public void checkServerTrusted(X509Certificate[] chain, String type) {}

            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        var context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] {trustAll}, null);
        return context;
    }
}
