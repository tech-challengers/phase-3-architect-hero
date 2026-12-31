package br.com.architecthero.auth.domain.model;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

/**
 * Value Object que representa a senha JÁ CRIPTOGRAFADA do usuário.
 * O domínio nunca conhece a senha em texto puro.
 */
public record PasswordHash(String value) implements ValueObject {

    public PasswordHash {
        if (value == null || value.isBlank()) {
            throw new ValidationException("INVALID_PASSWORD_HASH", "Password hash must not be blank");
        }
    }

    @Override
    public String toString() {
        return "********";
    }
}
