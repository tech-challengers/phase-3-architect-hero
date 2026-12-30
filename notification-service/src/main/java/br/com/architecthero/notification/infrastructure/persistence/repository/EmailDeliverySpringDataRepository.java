package br.com.architecthero.notification.infrastructure.persistence.repository;

import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.infrastructure.persistence.entity.EmailDeliveryJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailDeliverySpringDataRepository extends JpaRepository<EmailDeliveryJpaEntity, UUID> {

    Optional<EmailDeliveryJpaEntity> findByNotificationIdAndType(UUID notificationId, EmailType type);

    List<EmailDeliveryJpaEntity> findByNotificationId(UUID notificationId);
}
