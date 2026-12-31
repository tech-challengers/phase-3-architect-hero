package br.com.architecthero.auth.domain.event;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.messaging.event.EventTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Evento de domínio emitido pelo agregado {@code User} ao ser criado, atualizado ou excluído.
 * Carrega uma "foto" dos dados do usuário para virar o {@code UserEventPayload} na Outbox.
 */
public record UserChangedEvent(
        UUID eventId,
        Instant occurredOn,
        EventOperation operation,
        UUID userId,
        String name,
        String email,
        String phone,
        LocalDate birthDate,
        MaritalStatus maritalStatus,
        UserRole role
) implements DomainEvent {

    public UserChangedEvent {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(occurredOn, "occurredOn must not be null");
        Objects.requireNonNull(operation, "operation must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
    }

    @Override
    public String eventType() {
        return switch (operation) {
            case CREATED -> EventTypes.USER_CREATED;
            case UPDATED -> EventTypes.USER_UPDATED;
            case DELETED -> EventTypes.USER_DELETED;
        };
    }

    @Override
    public AggregateType aggregateType() {
        return AggregateType.USER;
    }

    @Override
    public String aggregateId() {
        return userId.toString();
    }
}
