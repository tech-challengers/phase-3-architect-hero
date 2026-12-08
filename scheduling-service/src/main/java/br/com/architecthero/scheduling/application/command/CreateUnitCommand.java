package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.vo.Address;

public record CreateUnitCommand(
        String name,
        String contactEmail,
        String phone,
        Address address
) {
}
