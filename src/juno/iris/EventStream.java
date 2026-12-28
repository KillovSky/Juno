package juno.iris;

import java.net.URI;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import juno.Config;
import juno.json.Json;

/** Eventos da Iris via Socket.IO (Engine.IO v4) sobre WebSocket. */
public final class EventStream {
    private static final String CLOSED = "";

    private final IrisClient client;
    private final Config config;
    private boolean established;

    public EventStream(IrisClient client, Config config) {
        this.client = client;
        this.config = config;
    }

    /** Entrega cada mensagem, reconectando com espera exponencial. Só sai se o login for recusado. */
    public void listen(Consumer<Message> handler) throws InterruptedException {
        long delay = 1;
        while (true) {
            established = false;
            try {
                consume(handler);
            } catch (AuthException | InterruptedException error) {
                throw error;
            } catch (Exception error) {
                delay = established ? 1 : delay;
                System.err.printf("Sem conexão (%s). Nova tentativa em %ds.%n", error.getMessage(), delay);
            }
            Thread.sleep(Duration.ofSeconds(delay));
            delay = Math.min(delay * 2, 60);
        }
    }

    private void consume(Consumer<Message> handler) throws Exception {
        // A Iris pode ter reiniciado desde a última conexão, então a sessão é renovada.
        var session = client.login(client.session());
        var frames = new LinkedBlockingQueue<String>();
        var address = URI.create(config.url().replaceFirst("^http", "ws") + "/socket.io/?EIO=4&transport=websocket");
        var socket = client.http().newWebSocketBuilder()
                .header("Cookie", "terminal_sid=" + session)
                .buildAsync(address, new Collector(frames))
                .get(15, TimeUnit.SECONDS);
        try {
            while (true) {
                var frame = frames.poll(90, TimeUnit.SECONDS);
                if (frame == null || frame.equals(CLOSED) || frame.startsWith("41") || frame.startsWith("44")) {
                    throw new IllegalStateException("conexão encerrada pela Iris");
                }
                if (frame.startsWith("0")) {
                    socket.sendText("40", true).join();
                } else if (frame.equals("2")) {
                    socket.sendText("3", true).join();
                } else if (frame.startsWith("40")) {
                    established = true;
                    System.out.println("Conectado à Iris.");
                } else if (frame.startsWith("42")) {
                    deliver(Json.parse(frame.substring(2)), handler);
                }
            }
        } finally {
            socket.abort();
        }
    }

    private void deliver(Json event, Consumer<Message> handler) {
        switch (event.at(0).asString()) {
            case "error" -> throw new IllegalStateException("sessão recusada");
            case "whatsapp:message" -> handler.accept(Message.parse(event.at(1), config));
            default -> { }
        }
    }

    /** Junta os fragmentos de cada quadro de texto e os coloca na fila. */
    private static final class Collector implements WebSocket.Listener {
        private final BlockingQueue<String> frames;
        private final StringBuilder partial = new StringBuilder();

        Collector(BlockingQueue<String> frames) {
            this.frames = frames;
        }

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                frames.add(partial.toString());
                partial.setLength(0);
            }
            socket.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket socket, int status, String reason) {
            frames.add(CLOSED);
            return null;
        }

        @Override
        public void onError(WebSocket socket, Throwable error) {
            frames.add(CLOSED);
        }
    }
}
