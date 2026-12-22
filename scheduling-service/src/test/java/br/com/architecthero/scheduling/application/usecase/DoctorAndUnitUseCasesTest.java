package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.application.command.CreateDoctorCommand;
import br.com.architecthero.scheduling.application.command.CreateUnitCommand;
import br.com.architecthero.scheduling.application.command.DeactivateDoctorCommand;
import br.com.architecthero.scheduling.application.command.DeactivateUnitCommand;
import br.com.architecthero.scheduling.application.command.GetDoctorQuery;
import br.com.architecthero.scheduling.application.command.GetUnitQuery;
import br.com.architecthero.scheduling.application.command.ListDoctorsQuery;
import br.com.architecthero.scheduling.application.command.ListUnitsQuery;
import br.com.architecthero.scheduling.application.command.UpdateDoctorCommand;
import br.com.architecthero.scheduling.application.command.UpdateUnitCommand;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DoctorAndUnitUseCasesTest {

    @Mock
    private DoctorRepositoryPort doctorRepository;
    @Mock
    private CareUnitRepositoryPort unitRepository;
    @Mock
    private EventPublisher eventPublisher;
    @Mock
    private SecurityContextPort securityContext;

    private final TransactionRunnerPort directTransactionRunner = new TransactionRunnerPort() {
        @Override
        public <T> T executeInTransaction(Supplier<T> action) {
            return action.get();
        }
    };
    private final ClockProvider clockProvider = TestFixtures.fixedClock();

    private CreateUnitUseCase createUnitUseCase;
    private UpdateUnitUseCase updateUnitUseCase;
    private DeactivateUnitUseCase deactivateUnitUseCase;
    private GetUnitUseCase getUnitUseCase;
    private ListUnitsUseCase listUnitsUseCase;

    private CreateDoctorUseCase createDoctorUseCase;
    private UpdateDoctorUseCase updateDoctorUseCase;
    private DeactivateDoctorUseCase deactivateDoctorUseCase;
    private GetDoctorUseCase getDoctorUseCase;
    private ListDoctorsUseCase listDoctorsUseCase;

    @BeforeEach
    void setUp() {
        createUnitUseCase = new CreateUnitUseCase(
                unitRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        updateUnitUseCase = new UpdateUnitUseCase(
                unitRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        deactivateUnitUseCase = new DeactivateUnitUseCase(
                unitRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        getUnitUseCase = new GetUnitUseCase(unitRepository, securityContext);
        listUnitsUseCase = new ListUnitsUseCase(unitRepository, securityContext);

        createDoctorUseCase = new CreateDoctorUseCase(
                doctorRepository, unitRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        updateDoctorUseCase = new UpdateDoctorUseCase(
                doctorRepository, unitRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        deactivateDoctorUseCase = new DeactivateDoctorUseCase(
                doctorRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        getDoctorUseCase = new GetDoctorUseCase(doctorRepository, securityContext);
        listDoctorsUseCase = new ListDoctorsUseCase(doctorRepository, securityContext);
    }

    @Test
    @DisplayName("Given PACIENTE role When attempting Doctor or Unit mutations Then throws ForbiddenException")
    void givenPatientRoleWhenMutatingDoctorsOrUnitsThenThrowsForbidden() {
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(UUID.randomUUID()));

        assertThatThrownBy(() -> createUnitUseCase.execute(
                new CreateUnitCommand("Unidade X", "u@x.com", "1133334444", TestFixtures.sampleAddress())
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> updateUnitUseCase.execute(
                new UpdateUnitCommand(UUID.randomUUID(), "Unidade X", "u@x.com", "1133334444", TestFixtures.sampleAddress(), true)
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> deactivateUnitUseCase.execute(new DeactivateUnitCommand(UUID.randomUUID())))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> createDoctorUseCase.execute(
                new CreateDoctorCommand(null, "Dr. X", "dr@x.com", "11999998888", "CRM-1234", Specialty.OTORRINO, UUID.randomUUID())
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> updateDoctorUseCase.execute(
                new UpdateDoctorCommand(UUID.randomUUID(), "Dr. X", "dr@x.com", "11999998888", Specialty.OTORRINO, UUID.randomUUID(), true)
        )).isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> deactivateDoctorUseCase.execute(new DeactivateDoctorCommand(UUID.randomUUID())))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("Given ENFERMEIRA role When managing CareUnit lifecycle Then saves and publishes outbox events and enforces uniqueness")
    void givenNurseWhenManagingUnitsThenEnforcesUniquenessAndPublishesEvents() {
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.nurseUser());
        CareUnit unit = TestFixtures.sampleUnit();

        when(unitRepository.existsByNameIgnoreCase("Unidade Paulista")).thenReturn(false);
        when(unitRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UnitResult created = createUnitUseCase.execute(
                new CreateUnitCommand("Unidade Paulista", "contato@paulista.med.br", "1133334444", TestFixtures.sampleAddress())
        );
        assertThat(created.name()).isEqualTo("Unidade Paulista");
        verify(eventPublisher).publishAll(any());

        when(unitRepository.existsByNameIgnoreCase("Unidade Paulista")).thenReturn(true);
        assertThatThrownBy(() -> createUnitUseCase.execute(
                new CreateUnitCommand("Unidade Paulista", "contato@paulista.med.br", "1133334444", TestFixtures.sampleAddress())
        )).isInstanceOf(ConflictException.class);

        when(unitRepository.findById(unit.getId().value())).thenReturn(Optional.of(unit));
        when(unitRepository.existsByNameIgnoreCase("Unidade Duplicada")).thenReturn(true);
        assertThatThrownBy(() -> updateUnitUseCase.execute(
                new UpdateUnitCommand(unit.getId().value(), "Unidade Duplicada", "c@p.com", "1133334444", TestFixtures.sampleAddress(), true)
        )).isInstanceOf(ConflictException.class);

        UnitResult updated = updateUnitUseCase.execute(
                new UpdateUnitCommand(unit.getId().value(), "Unidade Paulista", "novo@paulista.med.br", "1133334444", TestFixtures.sampleAddress(), true)
        );
        assertThat(updated.contactEmail()).isEqualTo("novo@paulista.med.br");

        deactivateUnitUseCase.execute(new DeactivateUnitCommand(unit.getId().value()));
        assertThat(unit.isActive()).isFalse();

        when(unitRepository.findAll(true)).thenReturn(List.of());
        assertThat(listUnitsUseCase.execute(new ListUnitsQuery(true))).isEmpty();
        assertThat(getUnitUseCase.execute(new GetUnitQuery(unit.getId().value())).id()).isEqualTo(unit.getId().value());
    }

    @Test
    @DisplayName("Given MEDICO role When managing Doctor lifecycle Then validates unit, CRM/email uniqueness, and publishes events")
    void givenDoctorRoleWhenManagingDoctorsThenValidatesConstraints() {
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.doctorUser());
        CareUnit unit = TestFixtures.sampleUnit();
        Doctor doctor = TestFixtures.sampleDoctor(unit.getId().value());

        when(unitRepository.findById(unit.getId().value())).thenReturn(Optional.of(unit));
        when(doctorRepository.existsByCrmIgnoreCase("CRM-SP-123456")).thenReturn(false);
        UUID doctorUserId = UUID.randomUUID();
        when(doctorRepository.existsByUserId(doctorUserId)).thenReturn(false);
        when(doctorRepository.existsByEmailIgnoreCase("carlos.silva@hospital.com")).thenReturn(false);
        when(doctorRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        DoctorResult created = createDoctorUseCase.execute(new CreateDoctorCommand(
                doctorUserId, "Dr. Carlos Silva", "carlos.silva@hospital.com",
                "11988887777", "CRM-SP-123456", Specialty.CARDIOLOGIA, unit.getId().value()
        ));
        assertThat(created.crm()).isEqualTo("CRM-SP-123456");

        // Duplicate user identity with different CRM and email
        when(doctorRepository.existsByUserId(doctorUserId)).thenReturn(true);
        assertThatThrownBy(() -> createDoctorUseCase.execute(new CreateDoctorCommand(
                doctorUserId, "Dr. Carlos Silva", "carlos.duplicado@hospital.com",
                "11988887777", "CRM-SP-999998", Specialty.CARDIOLOGIA, unit.getId().value()
        ))).isInstanceOf(ConflictException.class)
                .hasMessageContaining("vinculado a este usuário");

        // Duplicate CRM
        when(doctorRepository.existsByCrmIgnoreCase("CRM-SP-123456")).thenReturn(true);
        assertThatThrownBy(() -> createDoctorUseCase.execute(new CreateDoctorCommand(
                null, "Outro", "outro@hospital.com", "11988887777",
                "CRM-SP-123456", Specialty.CARDIOLOGIA, unit.getId().value()
        ))).isInstanceOf(ConflictException.class);

        // Duplicate Email on create
        when(doctorRepository.existsByCrmIgnoreCase("CRM-SP-999999")).thenReturn(false);
        when(doctorRepository.existsByEmailIgnoreCase("dup@hospital.com")).thenReturn(true);
        assertThatThrownBy(() -> createDoctorUseCase.execute(new CreateDoctorCommand(
                null, "Outro", "dup@hospital.com", "11988887777",
                "CRM-SP-999999", Specialty.CARDIOLOGIA, unit.getId().value()
        ))).isInstanceOf(ConflictException.class);

        // Update doctor
        when(doctorRepository.findById(doctor.getId().value())).thenReturn(Optional.of(doctor));
        when(doctorRepository.existsByEmailIgnoreCaseAndIdNot("carlos.novo@hospital.com", doctor.getId().value()))
                .thenReturn(false);
        DoctorResult updated = updateDoctorUseCase.execute(new UpdateDoctorCommand(
                doctor.getId().value(), "Dr. Carlos Atualizado", "carlos.novo@hospital.com",
                "11988887777", Specialty.CLINICO_GERAL, unit.getId().value(), true
        ));
        assertThat(updated.specialty()).isEqualTo(Specialty.CLINICO_GERAL);

        // Inactive unit rejection
        unit.deactivate(TestFixtures.FIXED_NOW_INSTANT);
        assertThatThrownBy(() -> createDoctorUseCase.execute(new CreateDoctorCommand(
                null, "Outro", "novo@hospital.com", "11988887777",
                "CRM-SP-000001", Specialty.CARDIOLOGIA, unit.getId().value()
        ))).isInstanceOf(BusinessRuleException.class);

        // Read & Deactivate
        when(doctorRepository.findByFilters(null, null, true)).thenReturn(List.of(doctor));
        assertThat(listDoctorsUseCase.execute(new ListDoctorsQuery(null, null, true))).hasSize(1);
        assertThat(getDoctorUseCase.execute(new GetDoctorQuery(doctor.getId().value())).id())
                .isEqualTo(doctor.getId().value());

        deactivateDoctorUseCase.execute(new DeactivateDoctorCommand(doctor.getId().value()));
        assertThat(doctor.isActive()).isFalse();

        UUID missingId = UUID.randomUUID();
        when(doctorRepository.findById(missingId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> getDoctorUseCase.execute(new GetDoctorQuery(missingId)))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
