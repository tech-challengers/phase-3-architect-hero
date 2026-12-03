package br.com.architecthero.commons.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Classe base para Aggregate Roots (DDD).
 * Permite registrar eventos de domínio internamente para publicação transacional (ex.: Outbox Pattern).
 *
 * @param <ID> Tipo do identificador do agregado
 */
public abstract class AggregateRoot<ID> extends Entity<ID> {

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    protected AggregateRoot(ID id) {
        super(id);
    }

    protected AggregateRoot(ID id, Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
    }

    protected void registerEvent(DomainEvent event) {
        domainEvents.add(Objects.requireNonNull(event, "DomainEvent must not be null"));
    }

    /**
     * Retorna uma cópia imutável dos eventos registrados sem removê-los.
     */
    public List<DomainEvent> getDomainEvents() {
        return Collections.unmodifiableList(domainEvents);
    }

    /**
     * Drena e retorna todos os eventos de domínio pendentes para persistência na Outbox ou publicação.
     */
    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public void clearDomainEvents() {
        domainEvents.clear();
    }
}
