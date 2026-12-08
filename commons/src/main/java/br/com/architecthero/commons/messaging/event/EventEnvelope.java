package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.UuidGenerator;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Envelope padrão de todos os eventos trafegados via Outbox e Kafka.
 *
 * @param <T> Tipo do payload específico do evento
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        AggregateType aggregateType,
        String aggregateId,
        EventOperation operation,
        Instant occurredAt,
        String correlationId,
        int schemaVersion,
        T payload
) {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public EventEnvelope {
        Objects.requireNonNull(eventId, "eventId must not be null");
        if (eventType == null || eventType.isBlank()) {
            throw new ValidationException("INVALID_EVENT_ENVELOPE", "eventType must not be blank");
        }
        Objects.requireNonNull(aggregateType, "aggregateType must not be null");
        if (aggregateId == null || aggregateId.isBlank()) {
            throw new ValidationException("INVALID_EVENT_ENVELOPE", "aggregateId must not be blank");
        }
        Objects.requireNonNull(operation, "operation must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        if (schemaVersion < 1) {
            throw new ValidationException("INVALID_EVENT_ENVELOPE", "schemaVersion must be >= 1");
        }
        Objects.requireNonNull(payload, "payload must not be null");
    }

    public static <T> EventEnvelope<T> of(
            String eventType,
            AggregateType aggregateType,
            String aggregateId,
            EventOperation operation,
            String correlationId,
            T payload
    ) {
        return new EventEnvelope<>(
                UuidGenerator.generate(),
                eventType,
                aggregateType,
                aggregateId,
                operation,
                Instant.now(),
                correlationId,
                CURRENT_SCHEMA_VERSION,
                payload
        );
    }
}
