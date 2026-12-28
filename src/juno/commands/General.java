package juno.commands;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import juno.iris.IrisClient;
import juno.iris.Message;
import juno.json.Json;

record General(IrisClient client, Supplier<List<String>> names) {

    void menu(Message message) throws IOException, InterruptedException {
        var list = names.get().stream().map(name -> message.prefix() + name).collect(Collectors.joining("\n"));
        client.reply(message, "Comandos Juno:\n" + list);
    }

    void ping(Message message) throws IOException, InterruptedException {
        client.api("react", Map.of(
                "chatId", message.chatId(),
                "msgId", message.id(),
                "emoji", "🏓",
                "remoteJid", message.data().get("key").get("remoteJid").asString(),
                "senderId", message.senderId()));
        client.reply(message, "Pong! (Java)");
    }

    void showEnv(Message message) throws IOException, InterruptedException {
        client.reply(message, Commands.truncate(message.env().toString()));
    }

    void group(Message message) throws IOException, InterruptedException {
        if (!message.isGroup()) {
            client.reply(message, "Use em um grupo.");
            return;
        }
        var data = client.api("group", Map.of("chatId", message.chatId()));
        var group = Json.parse(new String(data, StandardCharsets.UTF_8)).get("group");
        client.reply(message, "%s: %s membros, prefixo %s".formatted(
                group.get("name").asString(), group.get("memberCount").asString(), group.get("prefix").asString()));
    }
}
