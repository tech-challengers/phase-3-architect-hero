package br.com.architecthero.commons.domain.model;

import br.com.architecthero.commons.domain.exception.ValidationException;

import java.util.Objects;
import java.util.UUID;

/**
 * Implementação padrão de identificador baseado em UUID para entidades e agregados.
 */
public record UuidId(UUID value) implements Identifier<UUID> {

    public UuidId {
        Objects.requireNonNull(value, "UUID value must not be null");
    }

    public static UuidId generate() {
        return new UuidId(UuidGenerator.generate());
    }

    public static UuidId fromString(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ValidationException("INVALID_UUID", "UUID string must not be blank");
        }
        try {
            return new UuidId(UUID.fromString(raw.trim()));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("INVALID_UUID", "Invalid UUID format: " + raw);
        }
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
