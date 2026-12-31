package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.support.LogCapture;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Cada linha da tabela 5.6 do plano, contra um servidor HTTP simulado. */
class RestSchedulingGatewayTest {

    private static final String SECRET = "segredo-super-secreto-123";

    private record Received(String method, String path, String keyHeader, String contentType, String body) {
    }

    private HttpServer server;
    private final List<Received> received = new CopyOnWriteArrayList<>();
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private volatile long delayMillis;
    private RestSchedulingGateway gateway;
    private final UUID appointmentId = UUID.randomUUID();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        gateway = new RestSchedulingGateway("http://127.0.0.1:" + server.getAddress().getPort(), SECRET);
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        received.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                exchange.getRequestHeaders().getFirst("X-Notification-Service-Key"),
                exchange.getRequestHeaders().getFirst("Content-Type"),
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
        if (delayMillis > 0) {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        byte[] body = "{\"message\":\"corpo com dados internos\"}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(responseStatus.get(), body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private SchedulingCallResult call(int status) {
        responseStatus.set(status);
        return gateway.confirm(appointmentId, AppointmentStatus.CONFIRMADO);
    }

    @Test
    void sendsThePostWithTheSecretInTheHeaderAndTheStatusInTheBody() {
        call(200);

        assertThat(received).singleElement().satisfies(r -> {
            assertThat(r.method()).isEqualTo("POST");
            assertThat(r.path()).isEqualTo("/api/v1/appointments/" + appointmentId + "/confirmation");
            assertThat(r.keyHeader()).isEqualTo(SECRET);
            assertThat(r.contentType()).startsWith("application/json");
            assertThat(r.body()).isEqualTo("{\"status\":\"CONFIRMADO\"}");
        });
    }

    @Test
    void cancellationIsSentAsCancelado() {
        responseStatus.set(200);
        gateway.confirm(appointmentId, AppointmentStatus.CANCELADO);
        assertThat(received.get(0).body()).isEqualTo("{\"status\":\"CANCELADO\"}");
    }

    @Test
    void status200IsAccepted() {
        assertThat(call(200).kind()).isEqualTo(SchedulingCallResult.Kind.ACCEPTED);
    }

    @Test
    void status404And422AreDefinitiveRefusalsWithTheReason() {
        SchedulingCallResult notFound = call(404);
        assertThat(notFound.kind()).isEqualTo(SchedulingCallResult.Kind.REFUSED);
        assertThat(notFound.reason()).contains("404");

        SchedulingCallResult unprocessable = call(422);
        assertThat(unprocessable.kind()).isEqualTo(SchedulingCallResult.Kind.REFUSED);
        assertThat(unprocessable.reason()).contains("422");
    }

    @Test
    void status400IsAnInvalidRequest() {
        assertThat(call(400).kind()).isEqualTo(SchedulingCallResult.Kind.INVALID_REQUEST);
    }

    @Test
    void status403IsAForbiddenConfigurationProblemToRetry() {
        SchedulingCallResult result = call(403);
        assertThat(result.kind()).isEqualTo(SchedulingCallResult.Kind.FORBIDDEN);
        assertThat(result.reason()).contains("403");
    }

    @Test
    void serverErrorsAreTemporary() {
        for (int status : new int[]{500, 502, 503, 504}) {
            SchedulingCallResult result = call(status);
            assertThat(result.kind()).as("status %d", status).isEqualTo(SchedulingCallResult.Kind.TEMPORARY_FAILURE);
            assertThat(result.reason()).contains(String.valueOf(status));
        }
    }

    @Test
    void unexpectedStatusesAreRetriedInsteadOfDroppingTheResponse() {
        for (int status : new int[]{401, 408, 409, 429}) {
            SchedulingCallResult result = call(status);
            assertThat(result.kind()).as("status %d", status)
                    .isIn(SchedulingCallResult.Kind.TEMPORARY_FAILURE, SchedulingCallResult.Kind.FORBIDDEN);
        }
    }

    @Test
    void redirectsAreNotFollowedSoTheSecretNeverLeavesTheConfiguredHost() throws Exception {
        HttpServer other = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        List<Received> leaked = new CopyOnWriteArrayList<>();
        other.createContext("/", exchange -> {
            leaked.add(new Received(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("X-Notification-Service-Key"), null, null));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        other.start();
        try {
            server.removeContext("/");
            server.createContext("/", exchange -> {
                exchange.getResponseHeaders().add("Location",
                        "http://127.0.0.1:" + other.getAddress().getPort() + "/capturado");
                exchange.sendResponseHeaders(307, -1);
                exchange.close();
            });

            SchedulingCallResult result = gateway.confirm(appointmentId, AppointmentStatus.CONFIRMADO);

            assertThat(result.kind()).isEqualTo(SchedulingCallResult.Kind.TEMPORARY_FAILURE);
            assertThat(leaked).isEmpty();
        } finally {
            other.stop(0);
        }
    }

    @Test
    void noResponseIsTemporary() {
        server.stop(0);
        SchedulingCallResult result = gateway.confirm(appointmentId, AppointmentStatus.CONFIRMADO);
        assertThat(result.kind()).isEqualTo(SchedulingCallResult.Kind.TEMPORARY_FAILURE);
        assertThat(result.reason()).startsWith("Sem resposta do Scheduling");
    }

    @Test
    void timeoutIsTemporary() {
        RestSchedulingGateway impatient = new RestSchedulingGateway(
                "http://127.0.0.1:" + server.getAddress().getPort(), SECRET,
                Duration.ofSeconds(2), Duration.ofMillis(300));
        delayMillis = 1500;
        responseStatus.set(200);

        SchedulingCallResult result = impatient.confirm(appointmentId, AppointmentStatus.CONFIRMADO);

        assertThat(result.kind()).isEqualTo(SchedulingCallResult.Kind.TEMPORARY_FAILURE);
    }

    @Test
    void theSecretNeverAppearsInLogsReasonsOrMessagesWhateverTheOutcome() {
        try (LogCapture logs = new LogCapture()) {
            StringBuilder everything = new StringBuilder();
            for (int status : new int[]{200, 400, 403, 404, 422, 500, 503}) {
                SchedulingCallResult result = call(status);
                everything.append(result.reason()).append('\n');
            }
            server.stop(0);
            everything.append(gateway.confirm(appointmentId, AppointmentStatus.CONFIRMADO).reason());

            assertThat(everything.toString()).doesNotContain(SECRET);
            assertThat(logs.text()).doesNotContain(SECRET);
            assertThat(everything.toString()).doesNotContain("dados internos");
        }
    }

    @Test
    void aTrailingSlashInTheBaseUrlIsHarmless() {
        RestSchedulingGateway withSlash = new RestSchedulingGateway(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/", SECRET);
        responseStatus.set(200);

        assertThat(withSlash.confirm(appointmentId, AppointmentStatus.CONFIRMADO).kind())
                .isEqualTo(SchedulingCallResult.Kind.ACCEPTED);
        assertThat(received.get(0).path()).isEqualTo("/api/v1/appointments/" + appointmentId + "/confirmation");
    }
}
