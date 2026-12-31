package br.com.architecthero.scheduling.domain.event;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.messaging.event.UnitEventPayload;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record UnitDomainEvent(
        UUID eventId,
        Instant occurredOn,
        String eventType,
        String aggregateId,
        EventOperation operation,
        UnitEventPayload payload
) implements DomainEvent {

    public UnitDomainEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(occurredOn, "occurredOn must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(aggregateId, "aggregateId must not be null");
        Objects.requireNonNull(operation, "operation must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
    }

    @Override
    public AggregateType aggregateType() {
        return AggregateType.UNIT;
    }
}
