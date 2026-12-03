package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

/**
 * Value Object para nomes completos de usuários, médicos, pacientes e beneficiários.
 */
public record FullName(String value) implements ValueObject {

    private static final int MIN_LENGTH = 2;
    private static final int MAX_LENGTH = 150;

    public FullName {
        if (value == null || value.isBlank()) {
            throw new ValidationException("INVALID_NAME", "Name must not be blank");
        }
        String normalized = value.trim().replaceAll("\\s+", " ");
        if (normalized.length() < MIN_LENGTH || normalized.length() > MAX_LENGTH) {
            throw new ValidationException(
                    "INVALID_NAME",
                    String.format("Name length must be between %d and %d characters", MIN_LENGTH, MAX_LENGTH)
            );
        }
        value = normalized;
    }

    @Override
    public String toString() {
        return value;
    }
}
