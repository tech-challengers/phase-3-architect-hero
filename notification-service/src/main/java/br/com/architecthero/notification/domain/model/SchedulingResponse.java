package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.Entity;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Resposta do paciente a comunicar ao Scheduling. Salva antes da chamada REST e repetida até ser aceita,
 * recusada em definitivo ou expirada.
 */
public class SchedulingResponse extends Entity<UUID> {

    private static final int MAX_ERROR_LENGTH = 500;

    private final UUID notificationId;
    private final AppointmentStatus response;
    private ResponseDeliveryStatus status;
    private int attempts;
    private Instant nextAttemptAt;
    private Instant leaseUntil;
    private String lastError;
    private Instant deliveredAt;

    private SchedulingResponse(
            UUID id, UUID notificationId, AppointmentStatus response, ResponseDeliveryStatus status,
            int attempts, Instant nextAttemptAt, Instant leaseUntil, String lastError, Instant deliveredAt,
            Instant createdAt, Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.notificationId = Objects.requireNonNull(notificationId, "notificationId must not be null");
        this.response = Objects.requireNonNull(response, "response must not be null");
        if (response != AppointmentStatus.CONFIRMADO && response != AppointmentStatus.CANCELADO) {
            throw new BusinessRuleException("INVALID_SCHEDULING_RESPONSE",
                    "A resposta deve ser CONFIRMADO ou CANCELADO.");
        }
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.attempts = attempts;
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt, "nextAttemptAt must not be null");
        this.leaseUntil = leaseUntil;
        this.lastError = lastError;
        this.deliveredAt = deliveredAt;
    }

    public static SchedulingResponse create(UUID id, UUID notificationId, AppointmentStatus response, Instant now) {
        return new SchedulingResponse(id, notificationId, response, ResponseDeliveryStatus.PENDENTE, 0, now, null,
                null, null, now, now);
    }

    public static SchedulingResponse restore(
            UUID id, UUID notificationId, AppointmentStatus response, ResponseDeliveryStatus status,
            int attempts, Instant nextAttemptAt, Instant leaseUntil, String lastError, Instant deliveredAt,
            Instant createdAt, Instant updatedAt
    ) {
        return new SchedulingResponse(id, notificationId, response, status, attempts, nextAttemptAt, leaseUntil,
                lastError, deliveredAt, createdAt, updatedAt);
    }

    public void reserve(Instant now, Duration lease) {
        requirePending("reservar");
        if (nextAttemptAt.isAfter(now) || (leaseUntil != null && leaseUntil.isAfter(now))) {
            throw new BusinessRuleException("INVALID_RESPONSE_TRANSITION",
                    "A resposta ainda não está disponível para nova tentativa.");
        }
        this.leaseUntil = now.plus(lease);
        touch(now);
    }

    public void markDelivered(Instant now) {
        requirePending("marcar como entregue");
        this.status = ResponseDeliveryStatus.ENTREGUE;
        this.attempts++;
        this.deliveredAt = now;
        this.leaseUntil = null;
        this.lastError = null;
        touch(now);
    }

    /** Falha temporária: libera a reserva e agenda a próxima tentativa. */
    public void scheduleRetry(String error, Instant nextAttemptAt, Instant now) {
        requirePending("agendar nova tentativa");
        this.attempts++;
        this.lastError = truncate(error);
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt, "nextAttemptAt must not be null");
        this.leaseUntil = null;
        touch(now);
    }

    /** O Scheduling recusou em definitivo: não repetir. */
    public void refuse(String reason, Instant now) {
        requirePending("recusar");
        this.status = ResponseDeliveryStatus.RECUSADA;
        this.attempts++;
        this.lastError = truncate(reason);
        this.leaseUntil = null;
        touch(now);
    }

    /** A consulta começou antes de a resposta ser aceita. */
    public void expire(String reason, Instant now) {
        requirePending("expirar");
        this.status = ResponseDeliveryStatus.EXPIRADA;
        this.lastError = truncate(reason);
        this.leaseUntil = null;
        touch(now);
    }

    private void requirePending(String action) {
        if (status != ResponseDeliveryStatus.PENDENTE) {
            throw new BusinessRuleException("INVALID_RESPONSE_TRANSITION",
                    "Não é possível " + action + " uma resposta com situação " + status + ".");
        }
    }

    private static String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= MAX_ERROR_LENGTH ? text : text.substring(0, MAX_ERROR_LENGTH);
    }

    public UUID getNotificationId() { return notificationId; }
    public AppointmentStatus getResponse() { return response; }
    public ResponseDeliveryStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public Instant getLeaseUntil() { return leaseUntil; }
    public String getLastError() { return lastError; }
    public Instant getDeliveredAt() { return deliveredAt; }
}
