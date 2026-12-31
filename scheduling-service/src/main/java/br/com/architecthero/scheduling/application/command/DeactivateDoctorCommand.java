package br.com.architecthero.scheduling.application.command;

import java.util.UUID;

public record DeactivateDoctorCommand(UUID doctorId) {
}
