package br.com.architecthero.scheduling.domain.model;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.domain.event.AppointmentDomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppointmentDomainTest {

    @Test
    @DisplayName("Given valid weekday business hour slot When scheduling Appointment Then status is AGENDADO and APPOINTMENT_CREATED event is emitted")
    void givenValidSlotWhenSchedulingThenCreatesAppointmentAndEmitsEvent() {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot slot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 30));

        Appointment appointment = Appointment.schedule(
                slot,
                doctor,
                Specialty.CARDIOLOGIA,
                unit,
                UUID.randomUUID(),
                "João Paciente",
                new Email("joao@email.com"),
                new PhoneNumber("11999998888"),
                new FullName("João Paciente"),
                List.of(),
                TestFixtures.FIXED_NOW_LOCAL,
                TestFixtures.FIXED_NOW_INSTANT
        );

        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.AGENDADO);
        assertThat(appointment.isActive()).isTrue();
        List<DomainEvent> events = appointment.pullDomainEvents();
        assertThat(events).hasSize(1);
        AppointmentDomainEvent event = (AppointmentDomainEvent) events.getFirst();
        assertThat(event.eventType()).isEqualTo(EventTypes.APPOINTMENT_CREATED);
        assertThat(event.aggregateType()).isEqualTo(AggregateType.APPOINTMENT);
        assertThat(event.operation()).isEqualTo(EventOperation.CREATED);
        assertThat(event.payload().doctorName()).isEqualTo(doctor.getName().value());
        assertThat(event.payload().unitAddress().city()).isEqualTo("São Paulo");
    }

    @ParameterizedTest
    @DisplayName("Given weekend or outside business hours When scheduling Then throws BusinessRuleException")
    @CsvSource({
            "2026-12-12T10:00:00, WEEKEND_APPOINTMENT_NOT_ALLOWED",
            "2026-12-13T10:00:00, WEEKEND_APPOINTMENT_NOT_ALLOWED",
            "2026-12-08T07:59:00, OUTSIDE_BUSINESS_HOURS",
            "2026-12-08T18:00:00, OUTSIDE_BUSINESS_HOURS",
            "2026-12-08T21:00:00, OUTSIDE_BUSINESS_HOURS"
    })
    void givenInvalidDayOrHourWhenSchedulingThenThrowsBusinessRuleException(String dateTimeIso, String expectedCode) {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot invalidSlot = new TimeSlot(LocalDateTime.parse(dateTimeIso));

        assertThatThrownBy(() -> Appointment.schedule(
                invalidSlot,
                doctor,
                Specialty.CARDIOLOGIA,
                unit,
                UUID.randomUUID(),
                "Paciente",
                new Email("paciente@email.com"),
                new PhoneNumber("11999998888"),
                new FullName("Paciente Teste"),
                List.of(),
                TestFixtures.FIXED_NOW_LOCAL,
                TestFixtures.FIXED_NOW_INSTANT
        ))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo(expectedCode);
    }

    @Test
    @DisplayName("Given past dateTime When scheduling Then throws PAST_APPOINTMENT_NOT_ALLOWED")
    void givenPastDateTimeWhenSchedulingThenThrowsPastException() {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot pastSlot = new TimeSlot(LocalDateTime.of(2026, 12, 7, 9, 0));

        assertThatThrownBy(() -> Appointment.schedule(
                pastSlot,
                doctor,
                Specialty.CARDIOLOGIA,
                unit,
                UUID.randomUUID(),
                null,
                new Email("paciente@email.com"),
                new PhoneNumber("11999998888"),
                new FullName("Paciente Teste"),
                List.of(),
                TestFixtures.FIXED_NOW_LOCAL,
                TestFixtures.FIXED_NOW_INSTANT
        ))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("PAST_APPOINTMENT_NOT_ALLOWED");
    }

    @Test
    @DisplayName("Given inactive doctor, inactive unit, wrong unit, or specialty mismatch When scheduling Then throws BusinessRuleException")
    void givenInconsistentDoctorOrUnitWhenSchedulingThenThrowsBusinessRuleException() {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot validSlot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 10, 0));

        // Specialty mismatch
        assertThatThrownBy(() -> Appointment.schedule(
                validSlot, doctor, Specialty.OTORRINO, unit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("SPECIALTY_MISMATCH");

        // Doctor in another unit
        CareUnit otherUnit = TestFixtures.sampleUnit();
        assertThatThrownBy(() -> Appointment.schedule(
                validSlot, doctor, Specialty.CARDIOLOGIA, otherUnit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("DOCTOR_NOT_IN_UNIT");

        // Inactive unit
        CareUnit inactiveUnit = TestFixtures.sampleUnit();
        inactiveUnit.deactivate(TestFixtures.FIXED_NOW_INSTANT);
        Doctor doctorInInactiveUnit = TestFixtures.sampleDoctor(inactiveUnit.getId().value());
        assertThatThrownBy(() -> Appointment.schedule(
                validSlot, doctorInInactiveUnit, Specialty.CARDIOLOGIA, inactiveUnit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("UNIT_INACTIVE");

        // Inactive doctor
        doctor.deactivate(TestFixtures.FIXED_NOW_INSTANT);
        assertThatThrownBy(() -> Appointment.schedule(
                validSlot, doctor, Specialty.CARDIOLOGIA, unit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("DOCTOR_INACTIVE");
    }

    @Test
    @DisplayName("Given scheduled appointment When updating status and exams and then attempting invalid mutations Then enforces state machine")
    void givenAppointmentWhenTransitioningStatusThenEnforcesStateMachine() {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot slot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 10, 0));

        Appointment appointment = Appointment.schedule(
                slot, doctor, Specialty.CARDIOLOGIA, unit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        appointment.clearDomainEvents();

        // Confirm
        appointment.update(slot, AppointmentStatus.CONFIRMADO, List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CONFIRMADO);
        assertThat(appointment.pullDomainEvents().getFirst().eventType()).isEqualTo(EventTypes.APPOINTMENT_UPDATED);

        // Conclude even when slot is in the past relative to current time (slot did not change!)
        appointment.update(
                slot,
                AppointmentStatus.CONCLUIDO,
                List.of(TestFixtures.sampleExam()),
                slot.dateTime().plusHours(2),
                TestFixtures.FIXED_NOW_INSTANT
        );
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CONCLUIDO);
        assertThat(appointment.getExams()).hasSize(1);
        appointment.clearDomainEvents();

        // Terminal status cannot be updated or cancelled
        assertThatThrownBy(() -> appointment.update(
                slot, AppointmentStatus.CONFIRMADO, List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("APPOINTMENT_TERMINAL_STATUS");

        assertThatThrownBy(() -> appointment.cancel(TestFixtures.FIXED_NOW_INSTANT))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("CANNOT_CANCEL_COMPLETED_APPOINTMENT");
    }

    @Test
    @DisplayName("Given NAO_COMPARECEU appointment When transitioning to CONFIRMADO Then rejects invalid transition and allows cancel")
    void givenNoShowAppointmentWhenInvalidTransitionThenRejects() {
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());
        TimeSlot slot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 11, 0));

        Appointment appointment = Appointment.schedule(
                slot, doctor, Specialty.CARDIOLOGIA, unit,
                UUID.randomUUID(), "Paciente", new Email("p@e.com"), new PhoneNumber("11999998888"),
                new FullName("Paciente"), List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        appointment.update(slot, AppointmentStatus.NAO_COMPARECEU, List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT);
        appointment.clearDomainEvents();

        assertThatThrownBy(() -> appointment.update(
                slot, AppointmentStatus.CONFIRMADO, List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(BusinessRuleException.class).extracting("code").isEqualTo("INVALID_STATUS_TRANSITION");

        appointment.cancel(TestFixtures.FIXED_NOW_INSTANT);
        assertThat(appointment.isActive()).isFalse();
        assertThat(appointment.pullDomainEvents().getFirst().eventType()).isEqualTo(EventTypes.APPOINTMENT_DELETED);

        assertThatThrownBy(() -> appointment.cancel(TestFixtures.FIXED_NOW_INSTANT))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("APPOINTMENT_ALREADY_CANCELLED");
    }
}
