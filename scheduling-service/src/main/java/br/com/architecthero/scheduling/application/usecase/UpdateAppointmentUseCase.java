package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.UpdateAppointmentCommand;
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
import java.util.List;

public class UpdateAppointmentUseCase implements UseCase<UpdateAppointmentCommand, AppointmentResult> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final DoctorRepositoryPort doctorRepository;
    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public UpdateAppointmentUseCase(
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
    public AppointmentResult execute(UpdateAppointmentCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        return transactionRunner.executeInTransaction(() -> {
            Appointment appointment = appointmentRepository.findById(command.appointmentId())
                    .orElseThrow(() -> new EntityNotFoundException("Appointment", command.appointmentId()));

            if (currentUser.isPatient()) {
                if (!currentUser.userId().equals(appointment.getPatientId())) {
                    throw new ForbiddenException("Pacientes só podem atualizar seus próprios agendamentos.");
                }
                if (command.status() == AppointmentStatus.CONCLUIDO || command.status() == AppointmentStatus.NAO_COMPARECEU) {
                    throw new ForbiddenException("Apenas médicos ou enfermeiras podem concluir ou marcar não comparecimento.");
                }
                if (command.exams() != null && !command.exams().isEmpty()) {
                    throw new ForbiddenException("Apenas médicos ou enfermeiras podem registrar resultados de exames.");
                }
            }

            TimeSlot newSlot = new TimeSlot(command.appointmentDateTime());
            if (!newSlot.equals(appointment.getTimeSlot())) {
                if (command.status() != null && command.status() != AppointmentStatus.AGENDADO) {
                    throw new BusinessRuleException(
                            "RESCHEDULED_APPOINTMENT_MUST_BE_SCHEDULED",
                            "Um novo agendamento deve iniciar com status AGENDADO."
                    );
                }

                LocalDate date = newSlot.dateTime().toLocalDate();
                List<Appointment> existingDoctorAppointments = appointmentRepository.findByDoctorAndDateTimeRange(
                        appointment.getDoctorId(),
                        date.atStartOfDay(),
                        date.plusDays(1).atStartOfDay()
                );
                SchedulingPolicy.ensureNoDoctorConflict(newSlot, appointment.getId().value(), existingDoctorAppointments);

                Doctor doctor = doctorRepository.findByIdForScheduling(appointment.getDoctorId())
                        .orElseThrow(() -> new EntityNotFoundException("Doctor", appointment.getDoctorId()));
                CareUnit unit = unitRepository.findById(appointment.getUnitId())
                        .orElseThrow(() -> new EntityNotFoundException("CareUnit", appointment.getUnitId()));
                Appointment replacement = Appointment.schedule(
                        newSlot,
                        doctor,
                        appointment.getSpecialty(),
                        unit,
                        appointment.getPatientId(),
                        appointment.getPatientName(),
                        appointment.getPatientEmail(),
                        appointment.getPatientPhone(),
                        appointment.getBeneficiaryName(),
                        command.exams() == null ? appointment.getExams() : command.exams(),
                        clockProvider.localDateTimeNow(),
                        clockProvider.now()
                );

                appointment.cancel(clockProvider.now());
                appointmentRepository.save(appointment);
                Appointment savedReplacement = appointmentRepository.save(replacement);
                eventPublisher.publishAll(appointment.pullDomainEvents());
                eventPublisher.publishAll(replacement.pullDomainEvents());
                return SchedulingResultMapper.toResult(savedReplacement);
            }

            AppointmentStatus targetStatus = command.status() == null
                    ? appointment.getStatus()
                    : command.status();
            if (targetStatus == AppointmentStatus.CANCELADO) {
                appointment.cancel(clockProvider.now());
            } else {
                appointment.update(
                        newSlot,
                        targetStatus,
                        command.exams() == null ? appointment.getExams() : command.exams(),
                        clockProvider.localDateTimeNow(),
                        clockProvider.now()
                );
            }

            Appointment saved = appointmentRepository.save(appointment);
            eventPublisher.publishAll(appointment.pullDomainEvents());
            return SchedulingResultMapper.toResult(saved);
        });
    }
}
