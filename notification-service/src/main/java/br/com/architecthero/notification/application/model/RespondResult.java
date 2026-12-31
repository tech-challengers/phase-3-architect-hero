package br.com.architecthero.notification.application.model;

import br.com.architecthero.commons.domain.enums.ConfirmationStatus;

import java.time.Instant;
import java.util.UUID;

public record RespondResult(
        UUID notificationId,
        UUID appointmentId,
        ConfirmationStatus confirmationStatus,
        Instant updatedAt
) {
}
