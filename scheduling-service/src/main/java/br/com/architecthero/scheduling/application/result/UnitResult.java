package br.com.architecthero.scheduling.application.result;

import br.com.architecthero.commons.domain.vo.Address;

import java.util.UUID;

public record UnitResult(
        UUID id,
        String name,
        String contactEmail,
        String phone,
        Address address,
        boolean active
) {
}
