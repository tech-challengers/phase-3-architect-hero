package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.vo.Address;

import java.util.UUID;

public record UpdateUnitCommand(
        UUID unitId,
        String name,
        String contactEmail,
        String phone,
        Address address,
        boolean active
) {
}
