package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;

/**
 * Cliente REST do Scheduling: {@code POST /api/v1/appointments/{appointmentId}/confirmation}, com o segredo no
 * header {@code X-Notification-Service-Key}. O segredo não aparece em logs, mensagens de erro nem motivos.
 */
public class RestSchedulingGateway implements SchedulingGatewayPort {

    static final String KEY_HEADER = "X-Notification-Service-Key";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final RestClient restClient;
    private final String callbackSecret;

    public RestSchedulingGateway(String baseUrl, String callbackSecret) {
        this(baseUrl, callbackSecret, CONNECT_TIMEOUT, READ_TIMEOUT);
    }

    RestSchedulingGateway(String baseUrl, String callbackSecret, Duration connectTimeout, Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder()
                        .connectTimeout(connectTimeout)
                        .followRedirects(HttpClient.Redirect.NEVER)
                        .build());
        factory.setReadTimeout(readTimeout);
        this.restClient = RestClient.builder()
                .baseUrl(stripTrailingSlash(baseUrl))
                .requestFactory(factory)
                .build();
        this.callbackSecret = callbackSecret;
    }

    @Override
    public SchedulingCallResult confirm(UUID appointmentId, AppointmentStatus status) {
        try {
            int httpStatus = restClient.post()
                    .uri("/api/v1/appointments/{appointmentId}/confirmation", appointmentId)
                    .header(KEY_HEADER, callbackSecret)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"status\":\"" + status.name() + "\"}")
                    .exchange((request, response) -> response.getStatusCode().value());
            return classify(httpStatus);
        } catch (RuntimeException ex) {
            // Sem resposta (conexão recusada, tempo esgotado...). Só o tipo do erro, sem a mensagem.
            return SchedulingCallResult.temporaryFailure("Sem resposta do Scheduling (" + ex.getClass().getSimpleName() + ")");
        }
    }

    static SchedulingCallResult classify(int httpStatus) {
        if (httpStatus >= 200 && httpStatus < 300) {
            return SchedulingCallResult.accepted();
        }
        return switch (httpStatus) {
            case 404 -> SchedulingCallResult.refused("Scheduling respondeu 404: a consulta não existe.");
            case 422 -> SchedulingCallResult.refused(
                    "Scheduling respondeu 422: a mudança não é mais possível (consulta cancelada ou encerrada).");
            case 400 -> SchedulingCallResult.invalidRequest("Scheduling respondeu 400: corpo da chamada inválido.");
            case 401, 403 -> SchedulingCallResult.forbidden(
                    "Scheduling respondeu " + httpStatus + ": segredo de serviço recusado.");
            default -> SchedulingCallResult.temporaryFailure("Scheduling respondeu " + httpStatus + ".");
        };
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
