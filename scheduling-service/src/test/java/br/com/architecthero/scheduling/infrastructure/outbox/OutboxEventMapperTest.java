package br.com.architecthero.scheduling.infrastructure.outbox;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.outbox.OutboxEventData;
import br.com.architecthero.commons.outbox.OutboxStatus;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxEventMapperTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final OutboxEventMapper mapper = new OutboxEventMapper(objectMapper);

    @Test
    @DisplayName("Given Appointment, Doctor, and Unit domain events When mapping to OutboxEventData Then resolves correct topics and EventEnvelope JSON")
    void givenDomainEventsWhenMappingThenResolvesTopicsAndSerializesEnvelope() {
        CareUnit unit = CareUnit.create(
                new FullName("Unidade Centro"),
                new Email("centro@med.br"),
                new PhoneNumber("1133334444"),
                TestFixtures.sampleAddress(),
                TestFixtures.FIXED_NOW_INSTANT
        );
        DomainEvent unitEvent = unit.pullDomainEvents().getFirst();
        OutboxEventData unitOutbox = mapper.toOutboxEventData(unitEvent, "corr-unit");
        assertThat(unitOutbox.topic()).isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(unitOutbox.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(unitOutbox.eventType()).isEqualTo(EventTypes.UNIT_CREATED);

        Doctor doctor = Doctor.create(
                UUID.randomUUID(),
                new FullName("Dr. Silva"),
                new Email("silva@med.br"),
                new PhoneNumber("11988887777"),
                "CRM-SP-1111",
                Specialty.CARDIOLOGIA,
                unit.getId().value(),
                TestFixtures.FIXED_NOW_INSTANT
        );
        DomainEvent doctorEvent = doctor.pullDomainEvents().getFirst();
        OutboxEventData doctorOutbox = mapper.toOutboxEventData(doctorEvent, "corr-doc");
        assertThat(doctorOutbox.topic()).isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(doctorOutbox.eventType()).isEqualTo(EventTypes.DOCTOR_CREATED);

        Appointment appointment = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 30)),
                doctor,
                Specialty.CARDIOLOGIA,
                unit,
                UUID.randomUUID(),
                "Paciente",
                new Email("p@email.com"),
                new PhoneNumber("11999998888"),
                new FullName("Paciente"),
                List.of(TestFixtures.sampleExam()),
                TestFixtures.FIXED_NOW_LOCAL,
                TestFixtures.FIXED_NOW_INSTANT
        );
        DomainEvent appointmentEvent = appointment.pullDomainEvents().getFirst();
        OutboxEventData appointmentOutbox = mapper.toOutboxEventData(appointmentEvent, "corr-appt");
        assertThat(appointmentOutbox.topic()).isEqualTo(KafkaTopics.SCHEDULING_EVENTS);
        assertThat(appointmentOutbox.eventType()).isEqualTo(EventTypes.APPOINTMENT_CREATED);

        EventEnvelope<?> restored = objectMapper.readValue(appointmentOutbox.payload(), EventEnvelope.class);
        assertThat(restored.eventId()).isEqualTo(appointmentEvent.eventId());
        assertThat(restored.correlationId()).isEqualTo("corr-appt");
        assertThat(restored.aggregateType()).isEqualTo(AggregateType.APPOINTMENT);
    }

    @Test
    @DisplayName("Given unsupported DomainEvent implementation When mapping Then throws ValidationException")
    void givenUnsupportedDomainEventWhenMappingThenThrowsValidationException() {
        DomainEvent unknown = new DomainEvent() {
            @Override
            public UUID eventId() {
                return UUID.randomUUID();
            }

            @Override
            public Instant occurredOn() {
                return Instant.now();
            }

            @Override
            public String eventType() {
                return "UNKNOWN";
            }

            @Override
            public AggregateType aggregateType() {
                return AggregateType.USER;
            }

            @Override
            public String aggregateId() {
                return "1";
            }

            @Override
            public EventOperation operation() {
                return EventOperation.CREATED;
            }
        };

        assertThatThrownBy(() -> mapper.toOutboxEventData(unknown, "corr-1"))
                .isInstanceOf(ValidationException.class);
    }
}
