package br.com.architecthero.commons.outbox;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.UuidGenerator;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Contrato de dados da tabela Outbox compartilhado entre o scheduling-service (escrita transacional)
 * e o event-producer-service (polling e publicação no Kafka).
 */
public record OutboxEventData(
        UUID id,
        AggregateType aggregateType,
        String aggregateId,
        String eventType,
        EventOperation operation,
        String topic,
        String payload,
        OutboxStatus status,
        int retryCount,
        String errorMessage,
        Instant createdAt,
        Instant processedAt
) {

    public OutboxEventData {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(aggregateType, "aggregateType must not be null");
        if (aggregateId == null || aggregateId.isBlank()) {
            throw new ValidationException("INVALID_OUTBOX_EVENT", "aggregateId must not be blank");
        }
        if (eventType == null || eventType.isBlank()) {
            throw new ValidationException("INVALID_OUTBOX_EVENT", "eventType must not be blank");
        }
        Objects.requireNonNull(operation, "operation must not be null");
        if (topic == null || topic.isBlank()) {
            throw new ValidationException("INVALID_OUTBOX_EVENT", "topic must not be blank");
        }
        if (payload == null || payload.isBlank()) {
            throw new ValidationException("INVALID_OUTBOX_EVENT", "payload must not be blank");
        }
        Objects.requireNonNull(status, "status must not be null");
        if (retryCount < 0) {
            throw new ValidationException("INVALID_OUTBOX_EVENT", "retryCount must not be negative");
        }
        Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public static OutboxEventData pending(
            AggregateType aggregateType,
            String aggregateId,
            String eventType,
            EventOperation operation,
            String topic,
            String payload,
            Instant now
    ) {
        return new OutboxEventData(
                UuidGenerator.generate(),
                aggregateType,
                aggregateId,
                eventType,
                operation,
                topic,
                payload,
                OutboxStatus.PENDING,
                0,
                null,
                now != null ? now : Instant.now(),
                null
        );
    }

    public OutboxEventData markPublished(Instant processedAt) {
        return new OutboxEventData(
                id, aggregateType, aggregateId, eventType, operation, topic, payload,
                OutboxStatus.PUBLISHED, retryCount, null, createdAt, processedAt
        );
    }

    public OutboxEventData markFailed(String error, Instant processedAt) {
        return new OutboxEventData(
                id, aggregateType, aggregateId, eventType, operation, topic, payload,
                OutboxStatus.FAILED, retryCount + 1, error, createdAt, processedAt
        );
    }
}
