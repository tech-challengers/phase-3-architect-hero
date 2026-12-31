package br.com.architecthero.notification.infrastructure.persistence.adapter;

import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.notification.infrastructure.persistence.repository.SchedulingResponseSpringDataRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class SchedulingResponseRepositoryAdapter implements SchedulingResponseRepositoryPort {

    private final SchedulingResponseSpringDataRepository jpaRepository;

    public SchedulingResponseRepositoryAdapter(SchedulingResponseSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public SchedulingResponse save(SchedulingResponse response) {
        return PersistenceMapper.toDomain(jpaRepository.saveAndFlush(PersistenceMapper.toEntity(response)));
    }

    @Override
    public Optional<SchedulingResponse> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public Optional<SchedulingResponse> findByNotificationId(UUID notificationId) {
        return jpaRepository.findByNotificationId(notificationId).map(PersistenceMapper::toDomain);
    }

    @Override
    @Transactional
    public List<UUID> reserveDue(Instant now, Duration lease, int limit) {
        return jpaRepository.reserveDue(now, now.plus(lease), limit);
    }
}
