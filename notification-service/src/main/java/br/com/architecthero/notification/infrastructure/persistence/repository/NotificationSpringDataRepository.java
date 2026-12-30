package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.infrastructure.persistence.entity.NotificationJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface NotificationSpringDataRepository extends JpaRepository<NotificationJpaEntity, UUID> {

    Optional<NotificationJpaEntity> findByAppointmentId(UUID appointmentId);
}
