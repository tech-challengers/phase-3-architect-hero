package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Payload de Evento de Agendamento (criação, atualização e cancelamento/deleção).
 * Trafegado no tópico {@code architect-hero.scheduling.events} e consumido pelo
 * Notification Service e pelo History Service.
 */
public record AppointmentEventPayload(
        UUID appointmentId,
        LocalDateTime appointmentDateTime,
        AppointmentStatus status,
        UUID doctorId,
        String doctorName,
        Specialty specialty,
        UUID unitId,
        String unitName,
        String unitContactEmail,
        AddressPayload unitAddress,
        UUID patientId,
        String patientName,
        String patientEmail,
        String patientPhone,
        String beneficiaryName,
        List<ExamResultPayload> exams,
        EventOperation operation
) {

    public AppointmentEventPayload {
        exams = exams == null ? List.of() : List.copyOf(exams);
    }
}
