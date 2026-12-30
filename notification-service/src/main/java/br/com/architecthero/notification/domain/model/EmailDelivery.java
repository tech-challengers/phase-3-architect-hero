package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.Entity;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Um e-mail de cada tipo por notificação, com a situação do envio (RF26).
 * {@code PENDENTE} → {@code ENVIANDO} → {@code ENVIADO}; em falha temporária, {@code AGUARDANDO_RETRY};
 * no limite, {@code FALHOU}; se deixou de fazer sentido, {@code DESCARTADO}.
 */
public class EmailDelivery extends Entity<UUID> {

    private static final int MAX_ERROR_LENGTH = 500;

    private final UUID notificationId;
    private final EmailType type;
    private EmailStatus status;
    private Instant dueAt;
    private int attempts;
    private String lastError;
    private Instant sentAt;
    private Instant leaseUntil;
    private final UUID sourceEventId;

    private EmailDelivery(
            UUID id, UUID notificationId, EmailType type, EmailStatus status, Instant dueAt, int attempts,
            String lastError, Instant sentAt, Instant leaseUntil, UUID sourceEventId,
            Instant createdAt, Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.notificationId = Objects.requireNonNull(notificationId, "notificationId must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.dueAt = Objects.requireNonNull(dueAt, "dueAt must not be null");
        this.attempts = attempts;
        this.lastError = lastError;
        this.sentAt = sentAt;
        this.leaseUntil = leaseUntil;
        this.sourceEventId = sourceEventId;
    }

    public static EmailDelivery create(
            UUID id, UUID notificationId, EmailType type, Instant dueAt, UUID sourceEventId, Instant now
    ) {
        return new EmailDelivery(id, notificationId, type, EmailStatus.PENDENTE, dueAt, 0, null, null, null,
                sourceEventId, now, now);
    }

    public static EmailDelivery restore(
            UUID id, UUID notificationId, EmailType type, EmailStatus status, Instant dueAt, int attempts,
            String lastError, Instant sentAt, Instant leaseUntil, UUID sourceEventId,
            Instant createdAt, Instant updatedAt
    ) {
        return new EmailDelivery(id, notificationId, type, status, dueAt, attempts, lastError, sentAt,
                leaseUntil, sourceEventId, createdAt, updatedAt);
    }

    /** Reserva o envio. Só vale para e-mail aguardando envio ou com reserva vencida. */
    public void reserve(Instant now, Duration lease) {
        boolean waiting = status == EmailStatus.PENDENTE || status == EmailStatus.AGUARDANDO_RETRY;
        boolean expiredLease = status == EmailStatus.ENVIANDO && leaseUntil != null && !leaseUntil.isAfter(now);
        if (!waiting && !expiredLease) {
            throw invalid("reservar");
        }
        this.status = EmailStatus.ENVIANDO;
        this.leaseUntil = now.plus(lease);
        touch(now);
    }

    public void markSent(Instant now) {
        requireStatus(EmailStatus.ENVIANDO, "marcar como enviado");
        this.status = EmailStatus.ENVIADO;
        this.sentAt = now;
        this.leaseUntil = null;
        this.lastError = null;
        touch(now);
    }

    /** Falha temporária: conta a tentativa e aguarda o retry. */
    public void markRetryPending(String error, Instant now) {
        requireStatus(EmailStatus.ENVIANDO, "registrar falha temporária");
        this.status = EmailStatus.AGUARDANDO_RETRY;
        this.attempts++;
        this.lastError = truncate(error);
        this.leaseUntil = null;
        touch(now);
    }

    /**
     * Desistência: o limite de tentativas foi atingido e o e-mail não será mais enviado. A tentativa que falhou
     * por último já foi contada ao entrar em {@code AGUARDANDO_RETRY}; só se conta aqui se o envio estava em curso.
     */
    public void markFailed(String error, Instant now) {
        if (status != EmailStatus.PENDENTE && status != EmailStatus.AGUARDANDO_RETRY
                && status != EmailStatus.ENVIANDO) {
            throw invalid("marcar como falho");
        }
        if (status == EmailStatus.ENVIANDO) {
            this.attempts++;
        }
        this.status = EmailStatus.FALHOU;
        this.lastError = truncate(error);
        this.leaseUntil = null;
        touch(now);
    }

    /** Deixou de fazer sentido (consulta cancelada, encerrada ou iniciada). Não vale para o que já foi enviado. */
    public void discard(Instant now) {
        if (status == EmailStatus.DESCARTADO) {
            return;
        }
        if (status == EmailStatus.ENVIADO || status == EmailStatus.FALHOU) {
            throw invalid("descartar");
        }
        this.status = EmailStatus.DESCARTADO;
        this.leaseUntil = null;
        touch(now);
    }

    /** Aguardando envio ou nova tentativa. */
    public boolean isWaiting() {
        return status == EmailStatus.PENDENTE || status == EmailStatus.AGUARDANDO_RETRY;
    }

    public boolean isDiscardable() {
        return status == EmailStatus.PENDENTE
                || status == EmailStatus.AGUARDANDO_RETRY
                || status == EmailStatus.ENVIANDO;
    }

    /** O e-mail pode já ter chegado ao paciente: enviado, ou com envio em andamento. */
    public boolean countsAsSent() {
        return status == EmailStatus.ENVIADO || status == EmailStatus.ENVIANDO;
    }

    private void requireStatus(EmailStatus expected, String action) {
        if (status != expected) {
            throw invalid(action);
        }
    }

    private BusinessRuleException invalid(String action) {
        return new BusinessRuleException("INVALID_EMAIL_TRANSITION",
                "Não é possível " + action + " um e-mail com situação " + status + ".");
    }

    private static String truncate(String error) {
        if (error == null) {
            return null;
        }
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH);
    }

    public UUID getNotificationId() { return notificationId; }
    public EmailType getType() { return type; }
    public EmailStatus getStatus() { return status; }
    public Instant getDueAt() { return dueAt; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public Instant getSentAt() { return sentAt; }
    public Instant getLeaseUntil() { return leaseUntil; }
    public UUID getSourceEventId() { return sourceEventId; }
}
