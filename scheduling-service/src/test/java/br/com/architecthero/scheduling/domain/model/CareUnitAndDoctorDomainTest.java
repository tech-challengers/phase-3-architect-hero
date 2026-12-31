package br.com.architecthero.scheduling.domain.model;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.domain.event.DoctorDomainEvent;
import br.com.architecthero.scheduling.domain.event.UnitDomainEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CareUnitAndDoctorDomainTest {

    @Test
    @DisplayName("Given valid unit data When creating, updating and deactivating CareUnit Then domain events are emitted")
    void givenValidUnitDataWhenLifecycleTransitionsThenEventsAreEmitted() {
        CareUnit unit = CareUnit.create(
                new FullName("Unidade Paulista"),
                new Email("contato@paulista.med.br"),
                new PhoneNumber("1133334444"),
                TestFixtures.sampleAddress(),
                TestFixtures.FIXED_NOW_INSTANT
        );

        assertThat(unit.isActive()).isTrue();
        List<DomainEvent> createdEvents = unit.pullDomainEvents();
        assertThat(createdEvents).hasSize(1);
        UnitDomainEvent created = (UnitDomainEvent) createdEvents.getFirst();
        assertThat(created.eventType()).isEqualTo(EventTypes.UNIT_CREATED);
        assertThat(created.aggregateType()).isEqualTo(AggregateType.UNIT);
        assertThat(created.operation()).isEqualTo(EventOperation.CREATED);
        assertThat(created.payload().name()).isEqualTo("Unidade Paulista");

        unit.update(
                new FullName("Unidade Paulista Central"),
                new Email("central@paulista.med.br"),
                new PhoneNumber("1144445555"),
                TestFixtures.sampleAddress(),
                true,
                TestFixtures.FIXED_NOW_INSTANT.plusSeconds(60)
        );
        List<DomainEvent> updatedEvents = unit.pullDomainEvents();
        assertThat(updatedEvents).hasSize(1);
        assertThat(updatedEvents.getFirst().eventType()).isEqualTo(EventTypes.UNIT_UPDATED);
        assertThat(updatedEvents.getFirst().operation()).isEqualTo(EventOperation.UPDATED);

        unit.deactivate(TestFixtures.FIXED_NOW_INSTANT.plusSeconds(120));
        assertThat(unit.isActive()).isFalse();
        List<DomainEvent> deletedEvents = unit.pullDomainEvents();
        assertThat(deletedEvents).hasSize(1);
        assertThat(deletedEvents.getFirst().eventType()).isEqualTo(EventTypes.UNIT_DELETED);
        assertThat(deletedEvents.getFirst().operation()).isEqualTo(EventOperation.DELETED);
    }

    @Test
    @DisplayName("Given already inactive CareUnit When deactivating again Then throws BusinessRuleException")
    void givenInactiveUnitWhenDeactivateThenThrowBusinessRuleException() {
        CareUnit unit = TestFixtures.sampleUnit();
        unit.deactivate(TestFixtures.FIXED_NOW_INSTANT);
        unit.clearDomainEvents();

        assertThatThrownBy(() -> unit.deactivate(TestFixtures.FIXED_NOW_INSTANT))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("UNIT_ALREADY_INACTIVE");
    }

    @Test
    @DisplayName("Given valid doctor data When creating, updating and deactivating Doctor Then CRM is normalized and events are emitted")
    void givenValidDoctorDataWhenLifecycleTransitionsThenEventsAreEmitted() {
        UUID unitId = UUID.randomUUID();
        Doctor doctor = Doctor.create(
                UUID.randomUUID(),
                new FullName("Dr. Carlos Silva"),
                new Email("carlos@hospital.com"),
                new PhoneNumber("11988887777"),
                "  crm-sp-99887  ",
                Specialty.CARDIOLOGIA,
                unitId,
                TestFixtures.FIXED_NOW_INSTANT
        );

        assertThat(doctor.getCrm()).isEqualTo("CRM-SP-99887");
        assertThat(doctor.isActive()).isTrue();
        List<DomainEvent> createdEvents = doctor.pullDomainEvents();
        assertThat(createdEvents).hasSize(1);
        DoctorDomainEvent created = (DoctorDomainEvent) createdEvents.getFirst();
        assertThat(created.eventType()).isEqualTo(EventTypes.DOCTOR_CREATED);
        assertThat(created.aggregateType()).isEqualTo(AggregateType.DOCTOR);
        assertThat(created.payload().crm()).isEqualTo("CRM-SP-99887");

        doctor.update(
                new FullName("Dr. Carlos A. Silva"),
                new Email("carlos.a@hospital.com"),
                new PhoneNumber("11977776666"),
                Specialty.CLINICO_GERAL,
                unitId,
                true,
                TestFixtures.FIXED_NOW_INSTANT.plusSeconds(30)
        );
        assertThat(doctor.getSpecialty()).isEqualTo(Specialty.CLINICO_GERAL);
        assertThat(doctor.pullDomainEvents().getFirst().eventType()).isEqualTo(EventTypes.DOCTOR_UPDATED);

        doctor.deactivate(TestFixtures.FIXED_NOW_INSTANT.plusSeconds(60));
        assertThat(doctor.isActive()).isFalse();
        assertThat(doctor.pullDomainEvents().getFirst().eventType()).isEqualTo(EventTypes.DOCTOR_DELETED);
    }

    @Test
    @DisplayName("Given invalid CRM or already inactive doctor When creating or deactivating Then throws domain exception")
    void givenInvalidCrmOrInactiveDoctorWhenActingThenThrowDomainException() {
        UUID unitId = UUID.randomUUID();
        assertThatThrownBy(() -> Doctor.create(
                null,
                new FullName("Dr. Teste"),
                new Email("teste@hospital.com"),
                new PhoneNumber("11999990000"),
                "   ",
                Specialty.OTORRINO,
                unitId,
                TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(ValidationException.class);

        assertThatThrownBy(() -> Doctor.create(
                null,
                new FullName("Dr. Teste"),
                new Email("teste@hospital.com"),
                new PhoneNumber("11999990000"),
                "AB",
                Specialty.OTORRINO,
                unitId,
                TestFixtures.FIXED_NOW_INSTANT
        )).isInstanceOf(ValidationException.class);

        Doctor doctor = TestFixtures.sampleDoctor(unitId);
        doctor.deactivate(TestFixtures.FIXED_NOW_INSTANT);
        assertThatThrownBy(() -> doctor.deactivate(TestFixtures.FIXED_NOW_INSTANT))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code").isEqualTo("DOCTOR_ALREADY_INACTIVE");
    }
}
