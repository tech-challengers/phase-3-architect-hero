package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.notification.application.model.RespondResult;
import br.com.architecthero.notification.application.model.ResponseAction;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.domain.exception.OptimisticConflictException;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Registra a resposta do paciente. Valida o token e as regras, muda o status e cria a resposta a comunicar ao
 * Scheduling, tudo na mesma transação. Dois cliques simultâneos são resolvidos pela versão da notificação: quem
 * perde relê o estado e recebe sucesso (mesma resposta) ou a recusa.
 */
public class RespondNotificationUseCase
        implements UseCase<RespondNotificationUseCase.Command, RespondResult> {

    public record Command(UUID notificationId, String token, ResponseAction action) {
    }

    private static final int MAX_ATTEMPTS = 3;

    private final NotificationRepositoryPort notifications;
    private final SchedulingResponseRepositoryPort schedulingResponses;
    private final EmailDeliveryRepositoryPort emails;
    private final ResponseTokenPort tokens;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;

    public RespondNotificationUseCase(
            NotificationRepositoryPort notifications,
            SchedulingResponseRepositoryPort schedulingResponses,
            EmailDeliveryRepositoryPort emails,
            ResponseTokenPort tokens,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        this.notifications = notifications;
        this.schedulingResponses = schedulingResponses;
        this.emails = emails;
        this.tokens = tokens;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public RespondResult execute(Command command) {
        if (!tokens.isValid(command.notificationId(), command.token())) {
            throw new EntityNotFoundException("Notification", command.notificationId());
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return transactionRunner.executeInTransaction(() -> respond(command));
            } catch (OptimisticConflictException conflict) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw conflict;
                }
            }
        }
    }

    private RespondResult respond(Command command) {
        Notification notification = notifications.findById(command.notificationId())
                .orElseThrow(() -> new EntityNotFoundException("Notification", command.notificationId()));
        Instant now = clock.now();

        boolean changed;
        try {
            changed = command.action() == ResponseAction.CONFIRM ? notification.confirm(now) : notification.abort(now);
        } catch (ConflictException refusal) {
            throw withUnitContact(refusal, notification);
        }

        if (changed) {
            // A notificação é gravada primeiro: se outra resposta chegou antes, a versão barra esta gravação.
            notification = notifications.save(notification);
            AppointmentStatus response = command.action() == ResponseAction.CONFIRM
                    ? AppointmentStatus.CONFIRMADO : AppointmentStatus.CANCELADO;
            schedulingResponses.save(SchedulingResponse.create(
                    UuidGenerator.generate(), notification.getId(), response, now));
            if (command.action() == ResponseAction.ABORT) {
                discardUnsentEmails(notification, now);
            }
        }
        return new RespondResult(notification.getId(), notification.getAppointmentId(),
                notification.getConfirmationStatus(), notification.getUpdatedAt());
    }

    /** Abortar remove o lembrete e qualquer e-mail ainda não enviado. Um envio em andamento não é tocado. */
    private void discardUnsentEmails(Notification notification, Instant now) {
        for (EmailDelivery delivery : emails.findByNotificationId(notification.getId())) {
            if (delivery.isWaiting()) {
                delivery.discard(now);
                emails.save(delivery);
            }
        }
    }

    /** Toda recusa leva o contato da unidade, para o paciente saber com quem falar. */
    private static ConflictException withUnitContact(ConflictException refusal, Notification notification) {
        String contact = notification.getDetails().unitContactEmail();
        if (contact == null || contact.isBlank()) {
            return refusal;
        }
        Map<String, Object> details = new HashMap<>(refusal.getDetails());
        details.put(UNIT_CONTACT_EMAIL, contact);
        return new ConflictException(refusal.getCode(), refusal.getMessage(), details);
    }

    public static final String UNIT_CONTACT_EMAIL = "unitContactEmail";
}
