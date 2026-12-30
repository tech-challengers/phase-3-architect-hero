package br.com.architecthero.notification.domain.repository;

import br.com.architecthero.notification.domain.model.SchedulingResponse;

import java.util.Optional;
import java.util.UUID;

public interface SchedulingResponseRepositoryPort {

    SchedulingResponse save(SchedulingResponse response);

    Optional<SchedulingResponse> findById(UUID id);

    Optional<SchedulingResponse> findByNotificationId(UUID notificationId);
}
