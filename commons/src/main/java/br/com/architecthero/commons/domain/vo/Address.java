package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

import java.util.Objects;

/**
 * Value Object de Endereço para Unidades de Atendimento (inclui Município e Estado/UF).
 */
public record Address(
        String street,
        String number,
        String complement,
        String neighborhood,
        String city,
        BrazilianState state,
        String zipCode
) implements ValueObject {

    public Address {
        street = requireNonBlank(street, "street");
        number = requireNonBlank(number, "number");
        complement = complement == null || complement.isBlank() ? null : complement.trim();
        neighborhood = requireNonBlank(neighborhood, "neighborhood");
        city = requireNonBlank(city, "city");
        Objects.requireNonNull(state, "state must not be null");
        zipCode = normalizeZipCode(zipCode);
    }

    private static String requireNonBlank(String field, String fieldName) {
        if (field == null || field.isBlank()) {
            throw new ValidationException("INVALID_ADDRESS", fieldName + " must not be blank");
        }
        return field.trim();
    }

    private static String normalizeZipCode(String rawZip) {
        if (rawZip == null || rawZip.isBlank()) {
            throw new ValidationException("INVALID_ADDRESS", "zipCode must not be blank");
        }
        String digits = rawZip.replaceAll("\\D", "");
        if (digits.length() != 8) {
            throw new ValidationException("INVALID_ADDRESS", "zipCode (CEP) must contain 8 digits");
        }
        return digits;
    }

    public String formattedZipCode() {
        return zipCode.substring(0, 5) + "-" + zipCode.substring(5);
    }

    public String singleLine() {
        String comp = complement != null ? " - " + complement : "";
        return String.format("%s, %s%s, %s - %s/%s, CEP %s",
                street, number, comp, neighborhood, city, state.name(), formattedZipCode());
    }
}
