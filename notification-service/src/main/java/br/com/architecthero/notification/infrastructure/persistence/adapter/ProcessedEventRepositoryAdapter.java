package br.com.architecthero.notification.infrastructure.persistence.adapter;

import br.com.architecthero.notification.domain.repository.ProcessedEventRepositoryPort;
import br.com.architecthero.notification.infrastructure.persistence.repository.ProcessedEventSpringDataRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Repository
public class ProcessedEventRepositoryAdapter implements ProcessedEventRepositoryPort {

    private final ProcessedEventSpringDataRepository jpaRepository;

    public ProcessedEventRepositoryAdapter(ProcessedEventSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    @Transactional
    public boolean register(UUID eventId, UUID appointmentId, Instant processedAt) {
        return jpaRepository.insertIfAbsent(eventId, appointmentId, processedAt) == 1;
    }
}
