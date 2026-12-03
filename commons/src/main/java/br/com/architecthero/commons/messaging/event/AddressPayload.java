package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.vo.Address;

/**
 * Payload de endereço (inclui Município e Estado) trafegado nos eventos de Unidade e Agendamento.
 */
public record AddressPayload(
        String street,
        String number,
        String complement,
        String neighborhood,
        String city,
        BrazilianState state,
        String zipCode
) {

    public static AddressPayload from(Address address) {
        if (address == null) {
            return null;
        }
        return new AddressPayload(
                address.street(),
                address.number(),
                address.complement(),
                address.neighborhood(),
                address.city(),
                address.state(),
                address.zipCode()
        );
    }

    public Address toValueObject() {
        return new Address(street, number, complement, neighborhood, city, state, zipCode);
    }
}
