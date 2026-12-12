package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.util.UUID;

public record UpdateDoctorCommand(
        UUID doctorId,
        String name,
        String email,
        String phone,
        Specialty specialty,
        UUID unitId,
        boolean active
) {
}
