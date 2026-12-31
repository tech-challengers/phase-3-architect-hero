package br.com.architecthero.notification.support;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Consulta a caixa de e-mails do Mailpit pela API HTTP. */
public final class MailpitClient {

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final String api;

    public MailpitClient(String api) {
        this.api = api;
    }

    /** Mensagens enviadas para o destinatário. */
    public List<JsonNode> messagesTo(String recipient) {
        try {
            String query = URLEncoder.encode("to:" + recipient, StandardCharsets.UTF_8);
            JsonNode body = get("/search?query=" + query);
            List<JsonNode> messages = new ArrayList<>();
            body.path("messages").forEach(messages::add);
            return messages;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Mensagem completa, com HTML e texto. */
    public JsonNode message(String id) {
        try {
            return get("/message/" + id);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private JsonNode get(String path) throws Exception {
        HttpResponse<String> response = HTTP.send(
                HttpRequest.newBuilder(URI.create(api + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return JSON.readTree(response.body());
    }
}
