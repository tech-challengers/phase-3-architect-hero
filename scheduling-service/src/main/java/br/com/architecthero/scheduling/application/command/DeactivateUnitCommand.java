package br.com.architecthero.scheduling.application.command;

import java.util.UUID;

public record DeactivateUnitCommand(UUID unitId) {
}
