package br.com.architecthero.scheduling.infrastructure.outbox;

import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.outbox.OutboxEventData;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.OutboxEventJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.OutboxEventSpringDataRepository;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adaptador de saída que persiste eventos de domínio na tabela {@code outbox_events}
 * dentro da mesma transação ACID da entidade de negócio (Transactional Outbox Pattern).
 *
 * <p>TODO [event-producer-service - @Mayara Vieira da Silva]:
 * Implementar o Polling Publisher no {@code event-producer-service} para consultar
 * registros {@code PENDING} em {@code outbox_events}, publicar nos tópicos Kafka
 * ({@code architect-hero.scheduling.events} e {@code architect-hero.registration.events})
 * e atualizar o status para {@code PUBLISHED} ou {@code FAILED}.
 */
@Component
public class OutboxEventPublisherAdapter implements EventPublisher {

    public static final String CORRELATION_ID_MDC_KEY = "correlationId";

    private final OutboxEventSpringDataRepository outboxRepository;
    private final OutboxEventMapper outboxMapper;

    public OutboxEventPublisherAdapter(
            OutboxEventSpringDataRepository outboxRepository,
            OutboxEventMapper outboxMapper
    ) {
        this.outboxRepository = outboxRepository;
        this.outboxMapper = outboxMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(DomainEvent event) {
        String correlationId = resolveCorrelationId();
        OutboxEventData data = outboxMapper.toOutboxEventData(event, correlationId);
        OutboxEventJpaEntity entity = outboxMapper.toJpaEntity(data);
        outboxRepository.save(entity);
    }

    private String resolveCorrelationId() {
        String fromMdc = MDC.get(CORRELATION_ID_MDC_KEY);
        return fromMdc != null && !fromMdc.isBlank()
                ? fromMdc
                : UuidGenerator.generate().toString();
    }
}
