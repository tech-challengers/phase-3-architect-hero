package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

/**
 * Value Object para telefones (usado em usuários, agendamentos, SMS de notificação e histórico).
 * Armazena apenas dígitos normalizados (10 a 15 dígitos).
 */
public record PhoneNumber(String value) implements ValueObject {

    public PhoneNumber {
        if (value == null || value.isBlank()) {
            throw new ValidationException("INVALID_PHONE", "Phone number must not be blank");
        }
        String digits = value.replaceAll("\\D", "");
        if (digits.length() < 10 || digits.length() > 15) {
            throw new ValidationException(
                    "INVALID_PHONE",
                    "Phone number must contain between 10 and 15 digits"
            );
        }
        value = digits;
    }

    public String formattedBrazil() {
        if (value.length() == 11) {
            return String.format("(%s) %s-%s",
                    value.substring(0, 2), value.substring(2, 7), value.substring(7));
        }
        if (value.length() == 10) {
            return String.format("(%s) %s-%s",
                    value.substring(0, 2), value.substring(2, 6), value.substring(6));
        }
        return "+" + value;
    }

    @Override
    public String toString() {
        return value;
    }
}
