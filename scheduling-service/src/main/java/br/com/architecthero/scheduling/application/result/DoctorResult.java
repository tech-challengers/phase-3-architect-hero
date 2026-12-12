package br.com.architecthero.scheduling.application.result;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.util.UUID;

public record DoctorResult(
        UUID id,
        UUID userId,
        String name,
        String email,
        String phone,
        String crm,
        Specialty specialty,
        UUID unitId,
        boolean active
) {
}
