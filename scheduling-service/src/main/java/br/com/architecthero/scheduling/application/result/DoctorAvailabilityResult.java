package br.com.architecthero.scheduling.application.result;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record DoctorAvailabilityResult(
        UUID doctorId,
        String doctorName,
        Specialty specialty,
        UUID unitId,
        String unitName,
        List<LocalDateTime> availableSlots
) {
}
