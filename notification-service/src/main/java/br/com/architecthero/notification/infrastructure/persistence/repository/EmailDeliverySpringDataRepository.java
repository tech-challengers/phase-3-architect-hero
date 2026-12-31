package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.infrastructure.persistence.entity.EmailDeliveryJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailDeliverySpringDataRepository extends JpaRepository<EmailDeliveryJpaEntity, UUID> {

    Optional<EmailDeliveryJpaEntity> findByNotificationIdAndType(UUID notificationId, EmailType type);

    List<EmailDeliveryJpaEntity> findByNotificationId(UUID notificationId);

    List<EmailDeliveryJpaEntity> findBySourceEventId(UUID sourceEventId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE email_delivery
               SET status = 'ENVIANDO', lease_until = :leaseUntil, updated_at = :now
             WHERE id = :id
               AND due_at <= :now
               AND (status IN ('PENDENTE', 'AGUARDANDO_RETRY')
                    OR (status = 'ENVIANDO' AND lease_until <= :now))
            """, nativeQuery = true)
    int reserve(@Param("id") UUID id, @Param("now") Instant now, @Param("leaseUntil") Instant leaseUntil);

    @Query(value = """
            SELECT id FROM email_delivery
             WHERE type = 'LEMBRETE'
               AND ((status = 'PENDENTE' AND due_at <= :now)
                    OR (status = 'ENVIANDO' AND lease_until <= :now))
             ORDER BY due_at
             LIMIT :limit
               FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<UUID> findDueReminderIds(@Param("now") Instant now, @Param("limit") int limit);
}
