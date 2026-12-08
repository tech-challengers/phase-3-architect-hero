package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.Specialty;

import java.time.LocalDate;
import java.util.UUID;

public record GetAvailabilityQuery(
        LocalDate date,
        Specialty specialty,
        UUID unitId
) {
}
