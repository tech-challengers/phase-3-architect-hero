package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.UnauthorizedException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.application.command.CancelAppointmentCommand;
import br.com.architecthero.scheduling.application.command.CreateAppointmentCommand;
import br.com.architecthero.scheduling.application.command.GetAppointmentQuery;
import br.com.architecthero.scheduling.application.command.GetAvailabilityQuery;
import br.com.architecthero.scheduling.application.command.ListAppointmentsQuery;
import br.com.architecthero.scheduling.application.command.UpdateAppointmentCommand;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.application.result.DoctorAvailabilityResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentUseCasesTest {

    @Mock
    private AppointmentRepositoryPort appointmentRepository;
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

    private CreateAppointmentUseCase createUseCase;
    private UpdateAppointmentUseCase updateUseCase;
    private CancelAppointmentUseCase cancelUseCase;
    private GetAppointmentUseCase getUseCase;
    private ListAppointmentsUseCase listUseCase;
    private GetAvailabilityUseCase availabilityUseCase;

    private CareUnit unit;
    private Doctor doctor;

    @BeforeEach
    void setUp() {
        createUseCase = new CreateAppointmentUseCase(
                appointmentRepository, doctorRepository, unitRepository,
                eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        updateUseCase = new UpdateAppointmentUseCase(
                appointmentRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        cancelUseCase = new CancelAppointmentUseCase(
                appointmentRepository, eventPublisher, directTransactionRunner, securityContext, clockProvider
        );
        getUseCase = new GetAppointmentUseCase(appointmentRepository, securityContext);
        listUseCase = new ListAppointmentsUseCase(appointmentRepository, securityContext);
        availabilityUseCase = new GetAvailabilityUseCase(
                doctorRepository, unitRepository, appointmentRepository, securityContext, clockProvider
        );

        unit = TestFixtures.sampleUnit();
        doctor = TestFixtures.sampleDoctor(unit.getId().value());
    }

    @Test
    @DisplayName("Given authenticated PACIENTE scheduling for self When slot is free Then saves appointment and publishes outbox event")
    void givenPatientSchedulingForSelfWhenSlotIsFreeThenCreatesAndPublishesEvent() {
        UUID patientId = UUID.randomUUID();
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(patientId));
        when(doctorRepository.findById(doctor.getId().value())).thenReturn(Optional.of(doctor));
        when(unitRepository.findById(unit.getId().value())).thenReturn(Optional.of(unit));
        when(appointmentRepository.findByDoctorAndDateTimeRange(any(), any(), any())).thenReturn(List.of());
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        CreateAppointmentCommand cmd = new CreateAppointmentCommand(
                doctor.getId().value(), Specialty.CARDIOLOGIA, unit.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 30),
                patientId, "joao@email.com", "11999998888", "João Paciente", List.of()
        );

        AppointmentResult result = createUseCase.execute(cmd);

        assertThat(result.status()).isEqualTo(AppointmentStatus.AGENDADO);
        assertThat(result.patientId()).isEqualTo(patientId);
        verify(appointmentRepository).save(any(Appointment.class));
        verify(eventPublisher).publishAll(any());
    }

    @Test
    @DisplayName("Given PACIENTE trying to schedule for another patient or attach exams When creating Then throws ForbiddenException")
    void givenPatientSchedulingForAnotherOrWithExamsWhenCreatingThenThrowsForbidden() {
        UUID patientId = UUID.randomUUID();
        UUID otherPatientId = UUID.randomUUID();
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(patientId));

        CreateAppointmentCommand otherPatientCmd = new CreateAppointmentCommand(
                doctor.getId().value(), Specialty.CARDIOLOGIA, unit.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 30),
                otherPatientId, "outro@email.com", "11999998888", "Outro Paciente", List.of()
        );
        assertThatThrownBy(() -> createUseCase.execute(otherPatientCmd))
                .isInstanceOf(ForbiddenException.class);

        CreateAppointmentCommand withExamsCmd = new CreateAppointmentCommand(
                doctor.getId().value(), Specialty.CARDIOLOGIA, unit.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 30),
                patientId, "joao@email.com", "11999998888", "João Paciente", List.of(TestFixtures.sampleExam())
        );
        assertThatThrownBy(() -> createUseCase.execute(withExamsCmd))
                .isInstanceOf(ForbiddenException.class);

        verify(appointmentRepository, never()).save(any());
        verify(eventPublisher, never()).publishAll(any());
    }

    @Test
    @DisplayName("Given conflicting appointment for doctor When creating Then throws ConflictException without saving")
    void givenConflictingSlotWhenCreatingThenThrowsConflictException() {
        UUID patientId = UUID.randomUUID();
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.nurseUser());
        when(doctorRepository.findById(doctor.getId().value())).thenReturn(Optional.of(doctor));
        when(unitRepository.findById(unit.getId().value())).thenReturn(Optional.of(unit));

        Appointment existing = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 0)),
                doctor, Specialty.CARDIOLOGIA, unit, UUID.randomUUID(), "Maria",
                new Email("maria@email.com"), new PhoneNumber("11988887777"), new FullName("Maria Silva"),
                List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        when(appointmentRepository.findByDoctorAndDateTimeRange(any(), any(), any())).thenReturn(List.of(existing));

        CreateAppointmentCommand cmd = new CreateAppointmentCommand(
                doctor.getId().value(), Specialty.CARDIOLOGIA, unit.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 15),
                patientId, "joao@email.com", "11999998888", "João Paciente", List.of()
        );

        assertThatThrownBy(() -> createUseCase.execute(cmd))
                .isInstanceOf(ConflictException.class);
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    @DisplayName("Given unauthenticated user When executing use case Then throws UnauthorizedException")
    void givenUnauthenticatedUserWhenExecutingThenThrowsUnauthorized() {
        when(securityContext.requireCurrentUser()).thenThrow(new UnauthorizedException("Auth required"));

        assertThatThrownBy(() -> getUseCase.execute(new GetAppointmentQuery(UUID.randomUUID())))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("Given PACIENTE trying to update another patient's appointment or mark CONCLUIDO Then throws ForbiddenException")
    void givenPatientUpdatingForeignOrConcludingThenThrowsForbidden() {
        UUID ownerId = UUID.randomUUID();
        UUID anotherPatientId = UUID.randomUUID();
        Appointment appointment = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 0)),
                doctor, Specialty.CARDIOLOGIA, unit, ownerId, "Owner",
                new Email("owner@email.com"), new PhoneNumber("11988887777"), new FullName("Owner Patient"),
                List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        appointment.clearDomainEvents();
        when(appointmentRepository.findById(appointment.getId().value())).thenReturn(Optional.of(appointment));

        // Another patient
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(anotherPatientId));
        assertThatThrownBy(() -> updateUseCase.execute(new UpdateAppointmentCommand(
                appointment.getId().value(), LocalDateTime.of(2026, 12, 8, 15, 0),
                AppointmentStatus.CONFIRMADO, List.of()
        ))).isInstanceOf(ForbiddenException.class);

        // Owner trying CONCLUIDO
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(ownerId));
        assertThatThrownBy(() -> updateUseCase.execute(new UpdateAppointmentCommand(
                appointment.getId().value(), LocalDateTime.of(2026, 12, 8, 14, 0),
                AppointmentStatus.CONCLUIDO, List.of()
        ))).isInstanceOf(ForbiddenException.class);

        // Owner trying to add exams
        assertThatThrownBy(() -> updateUseCase.execute(new UpdateAppointmentCommand(
                appointment.getId().value(), LocalDateTime.of(2026, 12, 8, 14, 0),
                AppointmentStatus.CONFIRMADO, List.of(TestFixtures.sampleExam())
        ))).isInstanceOf(ForbiddenException.class);
    }

    @Test
    @DisplayName("Given MEDICO updating appointment to CONCLUIDO with exams When executing Then saves and publishes event")
    void givenDoctorUpdatingToConcluidoWithExamsWhenExecutingThenSavesAndPublishes() {
        UUID ownerId = UUID.randomUUID();
        Appointment appointment = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 0)),
                doctor, Specialty.CARDIOLOGIA, unit, ownerId, "Owner",
                new Email("owner@email.com"), new PhoneNumber("11988887777"), new FullName("Owner Patient"),
                List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        appointment.clearDomainEvents();
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.doctorUser());
        when(appointmentRepository.findById(appointment.getId().value())).thenReturn(Optional.of(appointment));
        when(appointmentRepository.findByDoctorAndDateTimeRange(any(), any(), any())).thenReturn(List.of(appointment));
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AppointmentResult result = updateUseCase.execute(new UpdateAppointmentCommand(
                appointment.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 0),
                AppointmentStatus.CONCLUIDO,
                List.of(TestFixtures.sampleExam())
        ));

        assertThat(result.status()).isEqualTo(AppointmentStatus.CONCLUIDO);
        assertThat(result.exams()).hasSize(1);
        verify(eventPublisher).publishAll(any());
    }

    @Test
    @DisplayName("Given appointment When PACIENTE cancels own vs another patient Then enforces ownership and emits event")
    void givenAppointmentWhenCancelingThenEnforcesOwnership() {
        UUID ownerId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        Appointment appointment = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 0)),
                doctor, Specialty.CARDIOLOGIA, unit, ownerId, "Owner",
                new Email("owner@email.com"), new PhoneNumber("11988887777"), new FullName("Owner Patient"),
                List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );
        appointment.clearDomainEvents();
        when(appointmentRepository.findById(appointment.getId().value())).thenReturn(Optional.of(appointment));

        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(otherId));
        assertThatThrownBy(() -> cancelUseCase.execute(new CancelAppointmentCommand(appointment.getId().value())))
                .isInstanceOf(ForbiddenException.class);

        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(ownerId));
        when(appointmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        cancelUseCase.execute(new CancelAppointmentCommand(appointment.getId().value()));

        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CANCELADO);
        verify(eventPublisher).publishAll(any());
    }

    @Test
    @DisplayName("Given queries When getting, listing, and checking availability Then respects RBAC and missing entity checks")
    void givenQueriesWhenExecutingThenRespectsRbacAndFilters() {
        UUID ownerId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        Appointment appointment = Appointment.schedule(
                new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 0)),
                doctor, Specialty.CARDIOLOGIA, unit, ownerId, "Owner",
                new Email("owner@email.com"), new PhoneNumber("11988887777"), new FullName("Owner Patient"),
                List.of(), TestFixtures.FIXED_NOW_LOCAL, TestFixtures.FIXED_NOW_INSTANT
        );

        // Missing entity -> EntityNotFoundException
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.doctorUser());
        when(appointmentRepository.findById(otherId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> getUseCase.execute(new GetAppointmentQuery(otherId)))
                .isInstanceOf(EntityNotFoundException.class);

        // Patient reading other's appointment -> ForbiddenException
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(otherId));
        when(appointmentRepository.findById(appointment.getId().value())).thenReturn(Optional.of(appointment));
        assertThatThrownBy(() -> getUseCase.execute(new GetAppointmentQuery(appointment.getId().value())))
                .isInstanceOf(ForbiddenException.class);

        // List scoped to patient
        when(securityContext.requireCurrentUser()).thenReturn(TestFixtures.patientUser(ownerId));
        assertThatThrownBy(() -> listUseCase.execute(new ListAppointmentsQuery(otherId, null, null, null)))
                .isInstanceOf(ForbiddenException.class);

        when(appointmentRepository.findByFilters(ownerId, null, null, null)).thenReturn(List.of(appointment));
        List<AppointmentResult> list = listUseCase.execute(new ListAppointmentsQuery(null, null, null, null));
        assertThat(list).hasSize(1);

        // Availability
        when(doctorRepository.findByFilters(Specialty.CARDIOLOGIA, unit.getId().value(), true)).thenReturn(List.of(doctor));
        when(unitRepository.findAll(true)).thenReturn(List.of(unit));
        when(appointmentRepository.findByDoctorAndDateTimeRange(any(), any(), any())).thenReturn(List.of(appointment));

        List<DoctorAvailabilityResult> availability = availabilityUseCase.execute(
                new GetAvailabilityQuery(LocalDate.of(2026, 12, 8), Specialty.CARDIOLOGIA, unit.getId().value())
        );
        assertThat(availability).hasSize(1);
        assertThat(availability.getFirst().availableSlots()).hasSize(19)
                .doesNotContain(LocalDateTime.of(2026, 12, 8, 14, 0));
    }
}
