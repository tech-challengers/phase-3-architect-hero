package br.com.architecthero.notification.domain.repository;

import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailDeliveryRepositoryPort {

    EmailDelivery save(EmailDelivery delivery);

    Optional<EmailDelivery> findById(UUID id);

    Optional<EmailDelivery> findByNotificationIdAndType(UUID notificationId, EmailType type);

    List<EmailDelivery> findByNotificationId(UUID notificationId);

    List<EmailDelivery> findBySourceEventId(UUID sourceEventId);

    /**
     * Reserva o envio com um {@code UPDATE} condicional: só uma instância consegue. Vale para e-mails
     * aguardando envio com {@code dueAt} vencido, ou em envio com a reserva vencida.
     *
     * @return {@code true} se esta chamada obteve a reserva
     */
    boolean tryReserve(UUID id, Instant now, Duration lease);

    /**
     * Lembretes prontos para envio: {@code PENDENTE} com {@code dueAt} vencido, ou {@code ENVIANDO} com a reserva
     * vencida. Usa {@code FOR UPDATE SKIP LOCKED}, então duas instâncias não disputam as mesmas linhas.
     * Precisa ser chamado dentro de uma transação, na qual as linhas devem ser reservadas.
     */
    List<UUID> findDueReminderIds(Instant now, int limit);
}
