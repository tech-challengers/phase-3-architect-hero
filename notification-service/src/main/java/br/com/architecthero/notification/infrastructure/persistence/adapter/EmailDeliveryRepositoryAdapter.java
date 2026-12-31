package br.com.architecthero.notification.infrastructure.persistence.adapter;

import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.notification.infrastructure.persistence.repository.EmailDeliverySpringDataRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class EmailDeliveryRepositoryAdapter implements EmailDeliveryRepositoryPort {

    private final EmailDeliverySpringDataRepository jpaRepository;

    public EmailDeliveryRepositoryAdapter(EmailDeliverySpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public EmailDelivery save(EmailDelivery delivery) {
        return PersistenceMapper.toDomain(jpaRepository.saveAndFlush(PersistenceMapper.toEntity(delivery)));
    }

    @Override
    public Optional<EmailDelivery> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public Optional<EmailDelivery> findByNotificationIdAndType(UUID notificationId, EmailType type) {
        return jpaRepository.findByNotificationIdAndType(notificationId, type).map(PersistenceMapper::toDomain);
    }

    @Override
    public List<EmailDelivery> findByNotificationId(UUID notificationId) {
        return jpaRepository.findByNotificationId(notificationId).stream().map(PersistenceMapper::toDomain).toList();
    }

    @Override
    public List<EmailDelivery> findBySourceEventId(UUID sourceEventId) {
        return jpaRepository.findBySourceEventId(sourceEventId).stream().map(PersistenceMapper::toDomain).toList();
    }

    @Override
    @Transactional
    public boolean tryReserve(UUID id, Instant now, Duration lease) {
        return jpaRepository.reserve(id, now, now.plus(lease)) == 1;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<UUID> findDueReminderIds(Instant now, int limit) {
        return jpaRepository.findDueReminderIds(now, limit);
    }
}
