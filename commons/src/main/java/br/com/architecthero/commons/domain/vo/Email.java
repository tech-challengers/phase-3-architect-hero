package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Value Object para e-mails (usuários, pacientes e contato de unidades).
 * Normaliza para lowercase e valida o formato.
 */
public record Email(String value) implements ValueObject {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    public Email {
        if (value == null || value.isBlank()) {
            throw new ValidationException("INVALID_EMAIL", "Email must not be blank");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new ValidationException("INVALID_EMAIL", "Invalid email format: " + value);
        }
        value = normalized;
    }

    @Override
    public String toString() {
        return value;
    }
}
