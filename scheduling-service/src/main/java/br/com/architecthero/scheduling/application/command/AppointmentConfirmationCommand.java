package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;

import java.util.UUID;

public record AppointmentConfirmationCommand(UUID appointmentId, AppointmentStatus status) {
}
