package br.com.architecthero.notification.infrastructure.web;

import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.notification.application.model.NotificationView;
import br.com.architecthero.notification.application.model.RespondResult;
import br.com.architecthero.notification.application.model.ResponseAction;
import br.com.architecthero.notification.application.usecase.RespondNotificationUseCase;
import br.com.architecthero.notification.application.usecase.ViewNotificationUseCase;
import br.com.architecthero.notification.infrastructure.web.api.NotificationsApi;
import br.com.architecthero.notification.infrastructure.web.dto.ConfirmationStatusDto;
import br.com.architecthero.notification.infrastructure.web.dto.NotificationConfirmationResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.UUID;

@RestController
public class NotificationController implements NotificationsApi {

    private final ViewNotificationUseCase viewNotification;
    private final RespondNotificationUseCase respondNotification;
    private final NotificationPageRenderer pageRenderer;

    public NotificationController(
            ViewNotificationUseCase viewNotification,
            RespondNotificationUseCase respondNotification,
            NotificationPageRenderer pageRenderer
    ) {
        this.viewNotification = viewNotification;
        this.respondNotification = respondNotification;
        this.pageRenderer = pageRenderer;
    }

    @Override
    public ResponseEntity<String> getNotificationPage(UUID notificationId, String token) {
        NotificationView view = viewNotification.execute(new ViewNotificationUseCase.Query(notificationId, token));
        HttpStatus status = view.state() == NotificationView.State.REFUSED ? HttpStatus.CONFLICT : HttpStatus.OK;
        return html(status, pageRenderer.render(view, token));
    }

    @Override
    public ResponseEntity<NotificationConfirmationResponse> confirmAppointment(UUID notificationId, String token) {
        return respond(notificationId, token, ResponseAction.CONFIRM);
    }

    @Override
    public ResponseEntity<NotificationConfirmationResponse> abortAppointment(UUID notificationId, String token) {
        return respond(notificationId, token, ResponseAction.ABORT);
    }

    private ResponseEntity<NotificationConfirmationResponse> respond(UUID id, String token, ResponseAction action) {
        RespondResult result = respondNotification.execute(new RespondNotificationUseCase.Command(id, token, action));
        return ResponseEntity.ok(new NotificationConfirmationResponse(
                result.notificationId(),
                result.appointmentId(),
                toDto(result.confirmationStatus()),
                result.updatedAt().atOffset(ZoneOffset.UTC)));
    }

    private static ConfirmationStatusDto toDto(ConfirmationStatus status) {
        return ConfirmationStatusDto.valueOf(status.name());
    }

    private static final MediaType HTML_UTF8 = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8);

    static ResponseEntity<String> html(HttpStatus status, String body) {
        return ResponseEntity.status(status).contentType(HTML_UTF8).body(body);
    }
}
