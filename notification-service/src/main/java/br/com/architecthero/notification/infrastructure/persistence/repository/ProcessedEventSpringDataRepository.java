package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.infrastructure.persistence.entity.NotificationJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

/**
 * Acesso à tabela {@code processed_event} por SQL nativo. O repositório é declarado sobre
 * {@link NotificationJpaEntity} apenas para ser registrado pelo Spring Data; as consultas não usam essa entidade.
 */
public interface ProcessedEventSpringDataRepository extends JpaRepository<NotificationJpaEntity, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO processed_event (event_id, appointment_id, processed_at)
            VALUES (:eventId, :appointmentId, :processedAt)
            ON CONFLICT (event_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("appointmentId") UUID appointmentId,
            @Param("processedAt") Instant processedAt
    );
}
