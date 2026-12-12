package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;

import java.time.LocalDate;
import java.util.UUID;

public record ListAppointmentsQuery(
        UUID patientId,
        UUID doctorId,
        AppointmentStatus status,
        LocalDate date
) {
}
