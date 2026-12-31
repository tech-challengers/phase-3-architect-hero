package br.com.architecthero.auth.infrastructure.outbox;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.outbox.OutboxEventData;
import br.com.architecthero.commons.outbox.OutboxStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Mapeamento da tabela compartilhada {@code outbox_events} (lida pelo event-producer-service).
 * Os campos espelham o contrato {@link OutboxEventData} do commons.
 */
@Entity
@Table(name = "outbox_events")
public class OutboxEventJpaEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "aggregate_type", nullable = false, length = 30)
    private AggregateType aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventOperation operation;

    @Column(nullable = false)
    private String topic;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxStatus status;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    protected OutboxEventJpaEntity() {
        // exigido pelo JPA
    }

    public static OutboxEventJpaEntity from(OutboxEventData data) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.id = data.id();
        entity.aggregateType = data.aggregateType();
        entity.aggregateId = data.aggregateId();
        entity.eventType = data.eventType();
        entity.operation = data.operation();
        entity.topic = data.topic();
        entity.payload = data.payload();
        entity.status = data.status();
        entity.retryCount = data.retryCount();
        entity.errorMessage = data.errorMessage();
        entity.createdAt = data.createdAt();
        entity.processedAt = data.processedAt();
        return entity;
    }

    public UUID getId() { return id; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public OutboxStatus getStatus() { return status; }
}
