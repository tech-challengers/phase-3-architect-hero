package br.com.architecthero.notification.support;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.messaging.event.AddressPayload;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class EventFixtures {

    private EventFixtures() {
    }

    public static AppointmentEventPayload payload(
            UUID appointmentId, LocalDateTime dateTime, AppointmentStatus status, String patientEmail
    ) {
        return new AppointmentEventPayload(
                appointmentId, dateTime, status,
                UUID.randomUUID(), "Dra. Ana Souza", Specialty.values()[0],
                UUID.randomUUID(), "Unidade Centro", "unidade@example.test",
                new AddressPayload("Rua das Flores", "100", null, "Centro", "São Paulo", BrazilianState.SP, "01001000"),
                UUID.randomUUID(), "Maria Paciente", patientEmail, "11999990000", "Maria Paciente",
                List.of(), EventOperation.CREATED);
    }

    public static EventEnvelope<AppointmentEventPayload> envelope(
            String eventType, Instant occurredAt, AppointmentEventPayload payload
    ) {
        EventOperation operation = switch (eventType) {
            case EventTypes.APPOINTMENT_CREATED -> EventOperation.CREATED;
            case EventTypes.APPOINTMENT_DELETED -> EventOperation.DELETED;
            default -> EventOperation.UPDATED;
        };
        return new EventEnvelope<>(UUID.randomUUID(), eventType, AggregateType.APPOINTMENT,
                payload.appointmentId().toString(), operation, occurredAt, "corr-" + UUID.randomUUID(),
                EventEnvelope.CURRENT_SCHEMA_VERSION, payload);
    }

    public static EventEnvelope<AppointmentEventPayload> created(
            Instant occurredAt, UUID appointmentId, LocalDateTime dateTime
    ) {
        return envelope(EventTypes.APPOINTMENT_CREATED, occurredAt,
                payload(appointmentId, dateTime, AppointmentStatus.AGENDADO, "maria@example.test"));
    }
}
