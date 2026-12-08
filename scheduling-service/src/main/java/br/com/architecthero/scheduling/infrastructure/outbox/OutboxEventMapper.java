package br.com.architecthero.scheduling.infrastructure.outbox;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.outbox.OutboxEventData;
import br.com.architecthero.scheduling.domain.event.AppointmentDomainEvent;
import br.com.architecthero.scheduling.domain.event.DoctorDomainEvent;
import br.com.architecthero.scheduling.domain.event.UnitDomainEvent;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.OutboxEventJpaEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class OutboxEventMapper {

    private final ObjectMapper objectMapper;

    public OutboxEventMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public OutboxEventData toOutboxEventData(DomainEvent event, String correlationId) {
        Object payload = extractPayload(event);

        EventEnvelope<Object> envelope = new EventEnvelope<>(
                event.eventId(),
                event.eventType(),
                event.aggregateType(),
                event.aggregateId(),
                event.operation(),
                event.occurredOn(),
                correlationId,
                EventEnvelope.CURRENT_SCHEMA_VERSION,
                payload
        );

        String serializedEnvelope = serialize(envelope);
        String topic = KafkaTopics.resolveMainTopic(event.aggregateType());

        return OutboxEventData.pending(
                event.aggregateType(),
                event.aggregateId(),
                event.eventType(),
                event.operation(),
                topic,
                serializedEnvelope,
                event.occurredOn()
        );
    }

    public OutboxEventJpaEntity toJpaEntity(OutboxEventData data) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.setId(data.id());
        entity.setAggregateType(data.aggregateType());
        entity.setAggregateId(data.aggregateId());
        entity.setEventType(data.eventType());
        entity.setOperation(data.operation());
        entity.setTopic(data.topic());
        entity.setPayload(data.payload());
        entity.setStatus(data.status());
        entity.setRetryCount(data.retryCount());
        entity.setErrorMessage(data.errorMessage());
        entity.setCreatedAt(data.createdAt());
        entity.setProcessedAt(data.processedAt());
        return entity;
    }

    private Object extractPayload(DomainEvent event) {
        return switch (event) {
            case AppointmentDomainEvent appointmentEvent -> appointmentEvent.payload();
            case DoctorDomainEvent doctorEvent -> doctorEvent.payload();
            case UnitDomainEvent unitEvent -> unitEvent.payload();
            default -> throw new ValidationException(
                    "UNSUPPORTED_DOMAIN_EVENT",
                    "Unsupported domain event type for outbox serialization: " + event.getClass().getSimpleName()
            );
        };
    }

    private String serialize(EventEnvelope<Object> envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Failed to serialize EventEnvelope for outbox persistence", ex);
        }
    }
}
