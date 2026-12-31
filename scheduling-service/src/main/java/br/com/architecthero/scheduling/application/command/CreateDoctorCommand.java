package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.util.UUID;

public record CreateDoctorCommand(
        UUID userId,
        String name,
        String email,
        String phone,
        String crm,
        Specialty specialty,
        UUID unitId
) {
}
