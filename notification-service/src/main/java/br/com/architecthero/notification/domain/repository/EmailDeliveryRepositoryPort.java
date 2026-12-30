package br.com.architecthero.notification.domain.repository;

import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailDeliveryRepositoryPort {

    EmailDelivery save(EmailDelivery delivery);

    Optional<EmailDelivery> findById(UUID id);

    Optional<EmailDelivery> findByNotificationIdAndType(UUID notificationId, EmailType type);

    List<EmailDelivery> findByNotificationId(UUID notificationId);
}
