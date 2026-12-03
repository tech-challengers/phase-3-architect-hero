package br.com.architecthero.commons.domain.model;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;

import java.time.Instant;
import java.util.UUID;

/**
 * Contrato base para Eventos de Domínio disparados por Aggregate Roots.
 */
public interface DomainEvent {

    UUID eventId();

    Instant occurredOn();

    String eventType();

    AggregateType aggregateType();

    String aggregateId();

    EventOperation operation();
}
