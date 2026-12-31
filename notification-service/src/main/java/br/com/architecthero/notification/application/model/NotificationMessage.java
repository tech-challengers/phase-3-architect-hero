package br.com.architecthero.notification.application.model;

import br.com.architecthero.notification.domain.enums.EmailType;

import java.time.ZonedDateTime;

/** Conteúdo de uma mensagem para o paciente, independente do canal. */
public record NotificationMessage(
        EmailType type,
        String recipient,
        String patientName,
        String beneficiaryName,
        ZonedDateTime appointmentDateTime,
        String doctorName,
        String unitName,
        String unitAddress,
        String unitContactEmail,
        String responseLink
) {
}
