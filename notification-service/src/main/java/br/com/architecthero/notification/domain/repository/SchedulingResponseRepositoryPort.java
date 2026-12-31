package br.com.architecthero.notification.domain.repository;

import br.com.architecthero.notification.domain.model.SchedulingResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SchedulingResponseRepositoryPort {

    SchedulingResponse save(SchedulingResponse response);

    Optional<SchedulingResponse> findById(UUID id);

    Optional<SchedulingResponse> findByNotificationId(UUID notificationId);

    /**
     * Reserva, em uma única instrução, as respostas prontas para entrega: {@code PENDENTE}, com a próxima tentativa
     * vencida e sem reserva ativa. Duas instâncias nunca recebem a mesma resposta ({@code SKIP LOCKED}).
     *
     * @return os IDs reservados, no máximo {@code limit}
     */
    List<UUID> reserveDue(Instant now, Duration lease, int limit);
}
