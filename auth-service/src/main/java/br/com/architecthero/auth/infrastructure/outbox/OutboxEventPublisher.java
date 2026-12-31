package br.com.architecthero.auth.infrastructure.outbox;

import br.com.architecthero.auth.domain.event.UserChangedEvent;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.UserEventPayload;
import br.com.architecthero.commons.outbox.OutboxEventData;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Implementa a porta {@link EventPublisher} gravando os eventos de domínio na tabela Outbox.
 *
 * <p>Deve ser chamado DENTRO da mesma transação que salvou o usuário (Transactional Outbox).
 * O event-producer-service lê os registros PENDING e publica no Kafka.
 *
 * <p>O {@code eventId} do envelope é o mesmo do evento de domínio, permitindo idempotência
 * nos consumidores (history-service).
 */
@Component
public class OutboxEventPublisher implements EventPublisher {

    private final SpringDataOutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    public OutboxEventPublisher(SpringDataOutboxRepository outboxRepository, JsonMapper jsonMapper) {
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void publish(DomainEvent event) {
        if (!(event instanceof UserChangedEvent userEvent)) {
            throw new IllegalArgumentException("Unsupported domain event: " + event.getClass().getName());
        }

        UserEventPayload payload = new UserEventPayload(
                userEvent.userId(),
                userEvent.name(),
                userEvent.email(),
                userEvent.phone(),
                userEvent.birthDate(),
                userEvent.maritalStatus(),
                userEvent.role(),
                userEvent.operation()
        );

        EventEnvelope<UserEventPayload> envelope = new EventEnvelope<>(
                userEvent.eventId(),
                userEvent.eventType(),
                userEvent.aggregateType(),
                userEvent.aggregateId(),
                userEvent.operation(),
                userEvent.occurredOn(),
                userEvent.eventId().toString(),
                EventEnvelope.CURRENT_SCHEMA_VERSION,
                payload
        );

        OutboxEventData outboxEvent = OutboxEventData.pending(
                userEvent.aggregateType(),
                userEvent.aggregateId(),
                userEvent.eventType(),
                userEvent.operation(),
                KafkaTopics.resolveMainTopic(userEvent.aggregateType()),
                jsonMapper.writeValueAsString(envelope),
                userEvent.occurredOn()
        );

        outboxRepository.save(OutboxEventJpaEntity.from(outboxEvent));
    }
}
