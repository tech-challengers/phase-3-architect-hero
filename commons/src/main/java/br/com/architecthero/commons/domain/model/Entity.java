package br.com.architecthero.commons.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * Classe base para Entidades de Domínio (DDD).
 * A igualdade entre entidades é determinada exclusivamente pelo seu identificador {@code id}.
 *
 * @param <ID> Tipo do identificador da entidade
 */
public abstract class Entity<ID> {

    private final ID id;
    private final Instant createdAt;
    private Instant updatedAt;

    protected Entity(ID id, Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "Entity id must not be null");
        this.createdAt = createdAt != null ? createdAt : Instant.now();
        this.updatedAt = updatedAt != null ? updatedAt : this.createdAt;
    }

    protected Entity(ID id) {
        this(id, Instant.now(), null);
    }

    public ID getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    protected void touch(Instant now) {
        this.updatedAt = Objects.requireNonNull(now, "updatedAt must not be null");
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Entity<?> entity = (Entity<?>) o;
        return Objects.equals(id, entity.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass(), id);
    }
}
