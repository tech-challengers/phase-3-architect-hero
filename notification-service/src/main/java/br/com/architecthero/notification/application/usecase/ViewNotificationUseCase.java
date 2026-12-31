package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.notification.application.model.NotificationView;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;

import java.util.UUID;

/** Dados da página aberta pelo link. Só lê: abrir o link nunca registra uma resposta. */
public class ViewNotificationUseCase implements UseCase<ViewNotificationUseCase.Query, NotificationView> {

    public record Query(UUID notificationId, String token) {
    }

    private final NotificationRepositoryPort notifications;
    private final ResponseTokenPort tokens;
    private final ClockProvider clock;

    public ViewNotificationUseCase(
            NotificationRepositoryPort notifications, ResponseTokenPort tokens, ClockProvider clock
    ) {
        this.notifications = notifications;
        this.tokens = tokens;
        this.clock = clock;
    }

    @Override
    public NotificationView execute(Query query) {
        // Token inválido e notificação inexistente têm a mesma resposta, para não revelar quais IDs existem.
        if (!tokens.isValid(query.notificationId(), query.token())) {
            throw new EntityNotFoundException("Notification", query.notificationId());
        }
        Notification notification = notifications.findById(query.notificationId())
                .orElseThrow(() -> new EntityNotFoundException("Notification", query.notificationId()));

        if (notification.getConfirmationStatus() == ConfirmationStatus.CONFIRMADA) {
            return view(notification, NotificationView.State.CONFIRMED, null);
        }
        if (notification.getConfirmationStatus() == ConfirmationStatus.ABORTADA
                && notification.getAbortedBy() == AbortedBy.PACIENTE) {
            return view(notification, NotificationView.State.ABORTED, null);
        }
        try {
            notification.ensureCanRespond(clock.now());
            return view(notification, NotificationView.State.AWAITING_RESPONSE, null);
        } catch (ConflictException refusal) {
            return view(notification, NotificationView.State.REFUSED, refusal);
        }
    }

    private NotificationView view(Notification notification, NotificationView.State state, ConflictException refusal) {
        AppointmentDetails d = notification.getDetails();
        boolean forSomeoneElse = d.beneficiaryName() != null && !d.beneficiaryName().isBlank()
                && !d.beneficiaryName().equals(d.patientName());
        return new NotificationView(
                notification.getId(),
                state,
                d.patientName(),
                forSomeoneElse ? d.beneficiaryName() : null,
                notification.getStartsAt().atZone(clock.zoneId()),
                d.doctorName(),
                d.unitName(),
                d.unitAddress(),
                d.unitContactEmail(),
                refusal == null ? null : refusal.getCode(),
                refusal == null ? null : refusal.getMessage());
    }
}
