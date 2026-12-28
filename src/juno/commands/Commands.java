package juno.commands;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import juno.Config;
import juno.iris.IrisClient;
import juno.iris.Message;

/** Registro e despacho de comandos. */
public final class Commands {
    @FunctionalInterface
    interface Handler {
        void run(Message message) throws Exception;
    }

    private record Command(Handler handler, boolean ownerOnly) {}

    private static final List<String> TRIGGERS = List.of("java test 123 +@", "javatest123+@");

    private final Map<String, Command> registry = new LinkedHashMap<>();
    private final IrisClient client;
    private final Config config;

    public Commands(IrisClient client, Config config) {
        this.client = client;
        this.config = config;

        var general = new General(client, () -> List.copyOf(registry.keySet()));
        var owner = new Owner(client);
        register("jvmenu", general::menu);
        register("jvping", general::ping);
        register("jvenv", general::showEnv);
        register("jvgrupo", general::group);
        registerOwner("jvapi", owner::api);
    }

    public void dispatch(Message message) {
        try {
            route(message);
        } catch (Exception error) {
            System.err.println("Falha ao responder: " + error.getMessage());
        }
    }

    private void register(String name, Handler handler) {
        registry.put(name, new Command(handler, false));
    }

    private void registerOwner(String name, Handler handler) {
        registry.put(name, new Command(handler, true));
    }

    private void route(Message message) throws Exception {
        var body = message.body().toLowerCase();
        if (TRIGGERS.stream().anyMatch(body::contains)) {
            client.reply(message, "✔️ OK!");
            return;
        }
        if (message.command().isEmpty()) {
            return;
        }
        var command = registry.get(message.command());
        if (command == null) {
            if (config.unknownReply()) {
                client.reply(message, "Esse comando não existe ainda!");
            }
            return;
        }
        if (command.ownerOnly() && !message.isOwner()) {
            return;
        }
        try {
            command.handler().run(message);
        } catch (Exception error) {
            client.reply(message, truncate("❌ " + error.getMessage()));
        }
    }

    static String truncate(String text) {
        return text.codePointCount(0, text.length()) <= 3500
                ? text
                : text.substring(0, text.offsetByCodePoints(0, 3500));
    }
}
