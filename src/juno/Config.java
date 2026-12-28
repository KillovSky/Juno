package juno;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import juno.json.Json;

/** Conteúdo de {@code settings/config.json}, com as variáveis {@code IRIS_*} aplicadas. */
public record Config(
        String url,
        String username,
        String password,
        boolean verifyTls,
        List<String> prefixes,
        List<String> owners,
        boolean unknownReply,
        boolean fromMe,
        Json permissions,
        long updateIntervalSeconds) {

    public static Config load(Path path) throws IOException {
        var content = Files.readString(path);
        var data = Json.parse(content.startsWith("\uFEFF") ? content.substring(1) : content);
        var iris = data.get("iris");
        var commands = data.get("commands");
        var interval = data.get("updates").get("intervalSeconds");
        return new Config(
                setting("IRIS_URL", iris.get("url")).replaceAll("/+$", ""),
                setting("IRIS_USERNAME", iris.get("username")),
                setting("IRIS_PASSWORD", iris.get("password")),
                iris.get("verifyTls").asBoolean(),
                commands.get("prefixes").asStrings().stream().filter(prefix -> !prefix.isEmpty()).toList(),
                commands.get("owners").asStrings(),
                commands.get("unknownReply").asBoolean(),
                commands.get("fromMe").asBoolean(),
                data.get("permissions"),
                interval.isNull() ? 3600 : Long.parseLong(interval.asString()));
    }

    public boolean allows(String permission) {
        return permissions.get(permission).asBoolean();
    }

    private static String setting(String variable, Json fallback) {
        var value = System.getenv(variable);
        return value == null || value.isEmpty() ? fallback.asString() : value;
    }
}
