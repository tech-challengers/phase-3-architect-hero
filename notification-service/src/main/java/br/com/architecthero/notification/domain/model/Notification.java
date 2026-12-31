package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import br.com.architecthero.notification.domain.enums.AbortedBy;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Notificação de uma consulta: guarda a resposta do paciente e a projeção dos dados necessários aos e-mails.
 * O Scheduling continua dono da consulta; aqui só se registra e repassa a resposta.
 */
public class Notification extends AggregateRoot<UUID> {

    private static final Set<AppointmentStatus> CLOSED_STATUSES =
            Set.of(AppointmentStatus.CANCELADO, AppointmentStatus.CONCLUIDO, AppointmentStatus.NAO_COMPARECEU);

    private final UUID appointmentId;
    private Instant startsAt;
    private AppointmentStatus appointmentStatus;
    private AppointmentDetails details;
    private ConfirmationStatus confirmationStatus;
    private AbortedBy abortedBy;
    private Instant respondedAt;
    private Instant lastEventAt;
    private String correlationId;
    private final Long version;

    private Notification(
            UUID id,
            UUID appointmentId,
            Instant startsAt,
            AppointmentStatus appointmentStatus,
            AppointmentDetails details,
            ConfirmationStatus confirmationStatus,
            AbortedBy abortedBy,
            Instant respondedAt,
            Instant lastEventAt,
            String correlationId,
            Long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.appointmentId = Objects.requireNonNull(appointmentId, "appointmentId must not be null");
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt must not be null");
        this.appointmentStatus = Objects.requireNonNull(appointmentStatus, "appointmentStatus must not be null");
        this.details = Objects.requireNonNull(details, "details must not be null");
        this.confirmationStatus = Objects.requireNonNull(confirmationStatus, "confirmationStatus must not be null");
        this.abortedBy = abortedBy;
        this.respondedAt = respondedAt;
        this.lastEventAt = Objects.requireNonNull(lastEventAt, "lastEventAt must not be null");
        this.correlationId = correlationId;
        this.version = version;
    }

    /** Nova notificação, ainda sem resposta do paciente. */
    public static Notification create(
            UUID id,
            UUID appointmentId,
            Instant startsAt,
            AppointmentStatus appointmentStatus,
            AppointmentDetails details,
            Instant occurredAt,
            String correlationId,
            Instant now
    ) {
        return new Notification(id, appointmentId, startsAt, appointmentStatus, details,
                ConfirmationStatus.PENDENTE, null, null, occurredAt, correlationId, null, now, now);
    }

    /** Cancelamento recebido antes da criação: nasce já abortada, para a criação atrasada não gerar e-mail. */
    public static Notification createAborted(
            UUID id,
            UUID appointmentId,
            Instant startsAt,
            AppointmentDetails details,
            Instant occurredAt,
            String correlationId,
            Instant now
    ) {
        return new Notification(id, appointmentId, startsAt, AppointmentStatus.CANCELADO, details,
                ConfirmationStatus.ABORTADA, AbortedBy.SCHEDULING, null, occurredAt, correlationId, null, now, now);
    }

    public static Notification restore(
            UUID id,
            UUID appointmentId,
            Instant startsAt,
            AppointmentStatus appointmentStatus,
            AppointmentDetails details,
            ConfirmationStatus confirmationStatus,
            AbortedBy abortedBy,
            Instant respondedAt,
            Instant lastEventAt,
            String correlationId,
            Long version,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new Notification(id, appointmentId, startsAt, appointmentStatus, details, confirmationStatus,
                abortedBy, respondedAt, lastEventAt, correlationId, version, createdAt, updatedAt);
    }

    // ---- Eventos de agendamento ----

    /** Evento mais antigo que o último já aplicado deve ser ignorado. */
    public boolean isStale(Instant occurredAt) {
        return occurredAt.isBefore(lastEventAt);
    }

    /** Aplica uma atualização que não é cancelamento. */
    public void applyUpdate(
            Instant startsAt,
            AppointmentStatus status,
            AppointmentDetails details,
            Instant occurredAt,
            String correlationId,
            Instant now
    ) {
        this.startsAt = Objects.requireNonNull(startsAt, "startsAt must not be null");
        this.appointmentStatus = Objects.requireNonNull(status, "status must not be null");
        this.details = Objects.requireNonNull(details, "details must not be null");
        this.lastEventAt = occurredAt;
        this.correlationId = correlationId;
        touch(now);
    }

    /**
     * Cancelamento vindo do Scheduling. Se o próprio paciente já tinha abortado, mantém "por paciente".
     */
    public void cancelByScheduling(Instant occurredAt, String correlationId, Instant now) {
        this.appointmentStatus = AppointmentStatus.CANCELADO;
        if (confirmationStatus != ConfirmationStatus.ABORTADA) {
            this.confirmationStatus = ConfirmationStatus.ABORTADA;
            this.abortedBy = AbortedBy.SCHEDULING;
        }
        this.lastEventAt = occurredAt;
        this.correlationId = correlationId;
        touch(now);
    }

    // ---- Resposta do paciente ----

    /** @return {@code true} se houve mudança; {@code false} se a mesma resposta já estava registrada. */
    public boolean confirm(Instant now) {
        if (confirmationStatus == ConfirmationStatus.CONFIRMADA) {
            return false;
        }
        ensureCanRespond(now);
        if (confirmationStatus == ConfirmationStatus.ABORTADA) {
            throw new ConflictException("NOTIFICATION_ALREADY_ABORTED",
                    "A consulta já foi abortada e não pode mais ser confirmada.");
        }
        this.confirmationStatus = ConfirmationStatus.CONFIRMADA;
        this.respondedAt = now;
        touch(now);
        return true;
    }

    /** @return {@code true} se houve mudança; {@code false} se o paciente já tinha abortado. */
    public boolean abort(Instant now) {
        if (confirmationStatus == ConfirmationStatus.ABORTADA && abortedBy == AbortedBy.PACIENTE) {
            return false;
        }
        ensureCanRespond(now);
        if (confirmationStatus == ConfirmationStatus.CONFIRMADA) {
            throw new ConflictException("NOTIFICATION_ALREADY_CONFIRMED",
                    "A consulta já foi confirmada; para cancelar, fale com a unidade.");
        }
        this.confirmationStatus = ConfirmationStatus.ABORTADA;
        this.abortedBy = AbortedBy.PACIENTE;
        this.respondedAt = now;
        touch(now);
        return true;
    }

    /** Verifica as recusas do RF14 que não dependem da resposta anterior. */
    public void ensureCanRespond(Instant now) {
        boolean cancelledByScheduling = confirmationStatus == ConfirmationStatus.ABORTADA
                && abortedBy == AbortedBy.SCHEDULING;
        if (cancelledByScheduling || appointmentStatus == AppointmentStatus.CANCELADO) {
            throw new ConflictException("APPOINTMENT_CANCELLED", "A consulta foi cancelada.");
        }
        if (CLOSED_STATUSES.contains(appointmentStatus)) {
            throw new ConflictException("APPOINTMENT_CLOSED", "A consulta já foi encerrada.");
        }
        if (hasStarted(now)) {
            throw new ConflictException("APPOINTMENT_STARTED", "A consulta já começou.",
                    Map.of("startsAt", startsAt.toString()));
        }
    }

    /** Consulta iniciada: horário atual igual ou posterior ao horário da consulta. */
    public boolean hasStarted(Instant now) {
        return !now.isBefore(startsAt);
    }

    /** Encerrada (concluída, não compareceu ou cancelada): não recebe mais e-mails. */
    public boolean isClosed() {
        return CLOSED_STATUSES.contains(appointmentStatus);
    }

    // ---- Acesso ----

    public UUID getAppointmentId() { return appointmentId; }
    public Instant getStartsAt() { return startsAt; }
    public AppointmentStatus getAppointmentStatus() { return appointmentStatus; }
    public AppointmentDetails getDetails() { return details; }
    public ConfirmationStatus getConfirmationStatus() { return confirmationStatus; }
    public AbortedBy getAbortedBy() { return abortedBy; }
    public Instant getRespondedAt() { return respondedAt; }
    public Instant getLastEventAt() { return lastEventAt; }
    public String getCorrelationId() { return correlationId; }
    public Long getVersion() { return version; }
}
