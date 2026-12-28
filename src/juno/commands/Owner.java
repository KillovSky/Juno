package juno.commands;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import juno.iris.IrisClient;
import juno.iris.Message;
import juno.json.Json;

record Owner(IrisClient client) {

    /** {@code !jvapi <ação> {json}} dá acesso a todo o catálogo. */
    void api(Message message) throws IOException, InterruptedException {
        var parts = message.arg().split(" ", 2);
        var params = Json.parse(parts.length > 1 ? parts[1] : "{}");
        if (!params.isObject()) {
            throw new IllegalArgumentException("Parâmetros: esperado um objeto JSON");
        }
        var data = client.api(parts[0], params.asMap());
        var text = parts[0].equals("media") ? data.length + " bytes" : new String(data, StandardCharsets.UTF_8);
        client.reply(message, Commands.truncate(text));
    }
}
