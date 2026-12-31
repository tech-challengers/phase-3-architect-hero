package br.com.architecthero.notification.domain.repository;

import br.com.architecthero.notification.domain.model.Notification;

import java.util.Optional;
import java.util.UUID;

public interface NotificationRepositoryPort {

    /**
     * @throws br.com.architecthero.notification.domain.exception.OptimisticConflictException se outra gravação
     *         alterou a notificação depois da leitura
     */
    Notification save(Notification notification);

    Optional<Notification> findById(UUID id);

    Optional<Notification> findByAppointmentId(UUID appointmentId);
}
