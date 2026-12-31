package br.com.architecthero.scheduling.infrastructure.persistence.repository;

import br.com.architecthero.commons.outbox.OutboxStatus;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.OutboxEventJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OutboxEventSpringDataRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {

    List<OutboxEventJpaEntity> findByStatusOrderByCreatedAtAsc(OutboxStatus status);
}
