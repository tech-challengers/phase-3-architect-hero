package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.infrastructure.persistence.entity.SchedulingResponseJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SchedulingResponseSpringDataRepository extends JpaRepository<SchedulingResponseJpaEntity, UUID> {

    Optional<SchedulingResponseJpaEntity> findByNotificationId(UUID notificationId);
}
