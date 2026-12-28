package juno.iris;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.regex.Pattern;
import juno.Config;
import juno.json.Json;

/** Evento da Iris acrescido dos campos de comando. */
public record Message(Json data, String prefix, String command, String arg, boolean isOwner) {
    private static final Pattern COMMAND = Pattern.compile("\\s*(\\S*)\\s*(.*)", Pattern.DOTALL);

    static Message parse(Json data, Config config) {
        var body = data.get("body").asString();
        var prefix = config.prefixes().stream().filter(body::startsWith).findFirst().orElse("");
        var command = "";
        var arg = "";
        if (!prefix.isEmpty()) {
            var matcher = COMMAND.matcher(body.substring(prefix.length()));
            if (matcher.matches()) {
                command = matcher.group(1).toLowerCase();
                arg = matcher.group(2);
            }
        }
        var sender = number(data.get("senderId").asString());
        var owner = config.owners().stream().anyMatch(candidate -> number(candidate).equals(sender));
        return new Message(data, prefix, command, arg, owner);
    }

    public String id() {
        return data.get("id").asString();
    }

    public String chatId() {
        return data.get("chatId").asString();
    }

    public String senderId() {
        return data.get("senderId").asString();
    }

    public String body() {
        return data.get("body").asString();
    }

    public boolean isGroup() {
        return data.get("isGroup").asBoolean();
    }

    public boolean fromMe() {
        return data.get("fromMe").asBoolean();
    }

    public Json env() {
        var env = new LinkedHashMap<>(data.asMap());
        env.put("isCmd", !command.isEmpty());
        env.put("prefix", prefix);
        env.put("command", command);
        env.put("arg", arg);
        env.put("args", arg.isBlank() ? List.of() : Arrays.asList(arg.strip().split("\\s+")));
        env.put("isOwner", isOwner);
        return new Json(env);
    }

    private static String number(String jid) {
        return jid.split("[@:]", 2)[0];
    }
}
