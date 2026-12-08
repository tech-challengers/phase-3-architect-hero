package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.util.UUID;

public record ListDoctorsQuery(
        Specialty specialty,
        UUID unitId,
        boolean activeOnly
) {
}
