package br.com.architecthero.notification.application.model;

import java.time.ZonedDateTime;
import java.util.UUID;

/** O que a página de resposta mostra ao paciente. */
public record NotificationView(
        UUID notificationId,
        State state,
        String patientName,
        String beneficiaryName,
        ZonedDateTime appointmentDateTime,
        String doctorName,
        String unitName,
        String unitAddress,
        String unitContactEmail,
        String refusalCode,
        String refusalMessage
) {

    public enum State {
        /** Ainda é possível confirmar ou abortar. */
        AWAITING_RESPONSE,
        /** O paciente já confirmou; a resposta é definitiva. */
        CONFIRMED,
        /** O paciente já abortou; a resposta é definitiva. */
        ABORTED,
        /** O link foi recusado: consulta cancelada, encerrada ou já iniciada. */
        REFUSED
    }
}
