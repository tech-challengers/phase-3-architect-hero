package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.CreateAppointmentCommand;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.policy.SchedulingPolicy;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class CreateAppointmentUseCase implements UseCase<CreateAppointmentCommand, AppointmentResult> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final DoctorRepositoryPort doctorRepository;
    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public CreateAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.appointmentRepository = appointmentRepository;
        this.doctorRepository = doctorRepository;
        this.unitRepository = unitRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public AppointmentResult execute(CreateAppointmentCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        if (currentUser.isPatient() && !currentUser.userId().equals(command.patientId())) {
            throw new ForbiddenException("Pacientes só podem realizar agendamentos para o próprio usuário.");
        }

        if (currentUser.isPatient() && command.exams() != null && !command.exams().isEmpty()) {
            throw new ForbiddenException("Apenas médicos ou enfermeiras podem registrar exames na criação do agendamento.");
        }

        return transactionRunner.executeInTransaction(() -> {
            Doctor doctor = doctorRepository.findByIdForScheduling(command.doctorId())
                    .orElseThrow(() -> new EntityNotFoundException("Doctor", command.doctorId()));
            CareUnit unit = unitRepository.findById(command.unitId())
                    .orElseThrow(() -> new EntityNotFoundException("CareUnit", command.unitId()));

            TimeSlot requestedSlot = new TimeSlot(command.appointmentDateTime());
            LocalDate appointmentDate = command.appointmentDateTime().toLocalDate();
            LocalDateTime dayStart = appointmentDate.atStartOfDay();
            LocalDateTime dayEnd = appointmentDate.plusDays(1).atStartOfDay();

            List<Appointment> existingDoctorAppointments = appointmentRepository
                    .findByDoctorAndDateTimeRange(doctor.getId().value(), dayStart, dayEnd);
            SchedulingPolicy.ensureNoDoctorConflict(requestedSlot, null, existingDoctorAppointments);

            String patientName = currentUser.isPatient() ? currentUser.name() : command.beneficiaryName();
            Appointment appointment = Appointment.schedule(
                    requestedSlot,
                    doctor,
                    command.specialty(),
                    unit,
                    command.patientId(),
                    patientName,
                    new Email(command.patientEmail()),
                    new PhoneNumber(command.patientPhone()),
                    new FullName(command.beneficiaryName()),
                    command.exams(),
                    clockProvider.localDateTimeNow(),
                    clockProvider.now()
            );

            Appointment saved = appointmentRepository.save(appointment);
            eventPublisher.publishAll(appointment.pullDomainEvents());
            return SchedulingResultMapper.toResult(saved);
        });
    }
}
