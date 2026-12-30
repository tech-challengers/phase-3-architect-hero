package br.com.architecthero.notification.infrastructure.persistence.adapter;

import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.notification.infrastructure.persistence.repository.NotificationSpringDataRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class NotificationRepositoryAdapter implements NotificationRepositoryPort {

    private final NotificationSpringDataRepository jpaRepository;

    public NotificationRepositoryAdapter(NotificationSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Notification save(Notification notification) {
        return PersistenceMapper.toDomain(jpaRepository.saveAndFlush(PersistenceMapper.toEntity(notification)));
    }

    @Override
    public Optional<Notification> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public Optional<Notification> findByAppointmentId(UUID appointmentId) {
        return jpaRepository.findByAppointmentId(appointmentId).map(PersistenceMapper::toDomain);
    }
}
