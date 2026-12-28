package juno;

import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.Executors;
import juno.commands.Commands;
import juno.iris.AuthException;
import juno.iris.EventStream;
import juno.iris.IrisClient;

/** Juno, plugin em Java para a Iris. */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        var config = Config.load(Path.of("settings/config.json"));
        if (!config.verifyTls()) {
            // Precisa ser definida antes de o HttpClient ser carregado.
            System.setProperty("jdk.internal.httpclient.disableHostnameVerification", "true");
        }
        var client = new IrisClient(config, Path.of("settings/endpoints.json"));
        var commands = new Commands(client, config);

        if (config.updateIntervalSeconds() > 0) {
            var interval = Duration.ofSeconds(config.updateIntervalSeconds());
            Thread.ofVirtual().start(() -> UpdateChecker.watch(interval));
        }

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            new EventStream(client, config).listen(message -> {
                if (!message.fromMe() || (config.fromMe() && !message.body().startsWith("\u200B"))) {
                    executor.submit(() -> commands.dispatch(message));
                }
            });
        } catch (AuthException error) {
            System.err.println(error.getMessage());
            System.exit(1);
        }
    }
}
