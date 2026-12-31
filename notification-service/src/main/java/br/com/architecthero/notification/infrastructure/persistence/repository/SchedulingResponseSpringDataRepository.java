package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.infrastructure.persistence.entity.SchedulingResponseJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SchedulingResponseSpringDataRepository extends JpaRepository<SchedulingResponseJpaEntity, UUID> {

    Optional<SchedulingResponseJpaEntity> findByNotificationId(UUID notificationId);

    @Query(value = """
            UPDATE scheduling_response
               SET lease_until = :leaseUntil, updated_at = :now
             WHERE id IN (SELECT id FROM scheduling_response
                           WHERE status = 'PENDENTE'
                             AND next_attempt_at <= :now
                             AND (lease_until IS NULL OR lease_until <= :now)
                           ORDER BY next_attempt_at
                           LIMIT :limit
                             FOR UPDATE SKIP LOCKED)
            RETURNING id
            """, nativeQuery = true)
    List<UUID> reserveDue(@Param("now") Instant now, @Param("leaseUntil") Instant leaseUntil,
                          @Param("limit") int limit);
}
