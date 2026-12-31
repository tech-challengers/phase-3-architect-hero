package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.ProcessedEventRepositoryPort;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Processa um evento de agendamento: registra o evento, cria ou atualiza a notificação e programa os e-mails.
 * Devolve os e-mails do evento que ainda precisam ser enviados; o envio acontece fora da transação.
 */
public class ProcessAppointmentEventUseCase
        implements UseCase<EventEnvelope<AppointmentEventPayload>, List<UUID>> {

    static final Duration REMINDER_ADVANCE = Duration.ofHours(24);

    private final NotificationRepositoryPort notifications;
    private final EmailDeliveryRepositoryPort emails;
    private final ProcessedEventRepositoryPort processedEvents;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;

    public ProcessAppointmentEventUseCase(
            NotificationRepositoryPort notifications,
            EmailDeliveryRepositoryPort emails,
            ProcessedEventRepositoryPort processedEvents,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        this.notifications = notifications;
        this.emails = emails;
        this.processedEvents = processedEvents;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public List<UUID> execute(EventEnvelope<AppointmentEventPayload> envelope) {
        AppointmentEventPayload payload = envelope.payload();
        validate(payload);

        // Um evento repetido (inclusive o reenvio por retry) não altera nada, mas retoma os e-mails pendentes.
        transactionRunner.runInTransaction(() -> apply(envelope));

        return emails.findBySourceEventId(envelope.eventId()).stream()
                .filter(EmailDelivery::isWaiting)
                .filter(delivery -> delivery.getType() != EmailType.LEMBRETE)
                .map(EmailDelivery::getId)
                .toList();
    }

    private void apply(EventEnvelope<AppointmentEventPayload> envelope) {
        AppointmentEventPayload payload = envelope.payload();
        Instant now = clock.now();

        if (!processedEvents.register(envelope.eventId(), payload.appointmentId(), now)) {
            return;
        }

        Instant startsAt = payload.appointmentDateTime().atZone(clock.zoneId()).toInstant();
        AppointmentDetails details = toDetails(payload);

        boolean cancellation = isCancellation(envelope);
        Notification existing = notifications.findByAppointmentId(payload.appointmentId()).orElse(null);
        if (existing == null) {
            if (cancellation) {
                // O cancelamento chegou antes da criação: a criação atrasada não gera e-mail (RF05).
                notifications.save(Notification.createAborted(UuidGenerator.generate(), payload.appointmentId(),
                        startsAt, details, envelope.occurredAt(), envelope.correlationId(), now));
            } else if (EventTypes.APPOINTMENT_CREATED.equals(envelope.eventType())) {
                create(envelope, startsAt, details, now);
            }
            return;
        }
        if (existing.isStale(envelope.occurredAt())) {
            return;
        }
        if (cancellation) {
            cancel(existing, envelope, now);
            return;
        }
        if (existing.getAppointmentStatus() == AppointmentStatus.CANCELADO) {
            // Uma consulta cancelada no Scheduling não volta: eventos posteriores não a reativam.
            return;
        }
        existing.applyUpdate(startsAt, payload.status(), details, envelope.occurredAt(),
                envelope.correlationId(), now);
        notifications.save(existing);
        if (existing.isClosed()) {
            // Concluída ou sem comparecimento: nada mais deve ser enviado, nem o lembrete.
            discardUnsent(existing, now);
        }
    }

    /** Cancelamento vem como {@code APPOINTMENT_DELETED} ou como atualização com status {@code CANCELADO}. */
    private static boolean isCancellation(EventEnvelope<AppointmentEventPayload> envelope) {
        return EventTypes.APPOINTMENT_DELETED.equals(envelope.eventType())
                || envelope.operation() == EventOperation.DELETED
                || envelope.payload().status() == AppointmentStatus.CANCELADO;
    }

    /**
     * Aplica o cancelamento vindo do Scheduling: aborta a notificação, descarta o que não foi enviado e, só se
     * as condições do RF27 valerem, programa o e-mail de aviso.
     */
    private void cancel(Notification notification, EventEnvelope<AppointmentEventPayload> envelope, Instant now) {
        notification.cancelByScheduling(envelope.occurredAt(), envelope.correlationId(), now);
        notifications.save(notification);

        List<EmailDelivery> deliveries = emails.findByNotificationId(notification.getId());
        boolean somethingWasSent = deliveries.stream()
                .anyMatch(d -> d.getType() != EmailType.CANCELAMENTO && d.countsAsSent());
        boolean alreadyNotified = deliveries.stream().anyMatch(d -> d.getType() == EmailType.CANCELAMENTO);

        discardUnsent(notification, now);

        boolean cancelledByScheduling = notification.getAbortedBy() == AbortedBy.SCHEDULING;
        if (cancelledByScheduling && !notification.hasStarted(now) && somethingWasSent && !alreadyNotified) {
            emails.save(EmailDelivery.create(UuidGenerator.generate(), notification.getId(), EmailType.CANCELAMENTO,
                    now, envelope.eventId(), now));
        }
    }

    /** Descarta os e-mails que ainda não saíram. O aviso de cancelamento nunca é descartado aqui. */
    private void discardUnsent(Notification notification, Instant now) {
        for (EmailDelivery delivery : emails.findByNotificationId(notification.getId())) {
            if (delivery.isWaiting() && delivery.getType() != EmailType.CANCELAMENTO) {
                delivery.discard(now);
                emails.save(delivery);
            }
        }
    }

    private void create(
            EventEnvelope<AppointmentEventPayload> envelope, Instant startsAt, AppointmentDetails details, Instant now
    ) {
        AppointmentEventPayload payload = envelope.payload();
        Notification notification = notifications.save(Notification.create(
                UuidGenerator.generate(), payload.appointmentId(), startsAt, payload.status(), details,
                envelope.occurredAt(), envelope.correlationId(), now));

        if (!startsAt.isAfter(now)) {
            return;
        }
        List<EmailDelivery> toCreate = new ArrayList<>();
        toCreate.add(EmailDelivery.create(UuidGenerator.generate(), notification.getId(), EmailType.CONFIRMACAO,
                now, envelope.eventId(), now));
        // Lembrete só se faltar mais de 24 horas; com 24 horas ou menos, o e-mail de confirmação basta.
        if (Duration.between(now, startsAt).compareTo(REMINDER_ADVANCE) > 0) {
            toCreate.add(EmailDelivery.create(UuidGenerator.generate(), notification.getId(), EmailType.LEMBRETE,
                    startsAt.minus(REMINDER_ADVANCE), envelope.eventId(), now));
        }
        toCreate.forEach(emails::save);
    }

    private static AppointmentDetails toDetails(AppointmentEventPayload payload) {
        return new AppointmentDetails(
                payload.patientName(),
                payload.patientEmail(),
                payload.beneficiaryName(),
                payload.doctorName(),
                payload.unitName(),
                AddressFormatter.format(payload.unitAddress()),
                payload.unitContactEmail());
    }

    /** Eventos inválidos não adiantam retentativa. A mensagem de erro não leva dados pessoais. */
    private static void validate(AppointmentEventPayload payload) {
        if (payload.appointmentId() == null) {
            throw invalid("appointmentId ausente");
        }
        if (payload.appointmentDateTime() == null) {
            throw invalid("appointmentDateTime ausente");
        }
        if (payload.status() == null) {
            throw invalid("status ausente");
        }
        if (payload.patientEmail() == null || payload.patientEmail().isBlank()
                || !payload.patientEmail().contains("@")) {
            throw invalid("e-mail do paciente ausente ou inválido");
        }
        if (payload.patientName() == null || payload.patientName().isBlank()) {
            throw invalid("nome do paciente ausente");
        }
    }

    private static ValidationException invalid(String reason) {
        return new ValidationException("INVALID_APPOINTMENT_EVENT", "Evento de agendamento inválido: " + reason);
    }
}
