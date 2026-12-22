package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.scheduling.application.command.AppointmentConfirmationCommand;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;

public class ReceiveAppointmentConfirmationUseCase
        implements UseCase<AppointmentConfirmationCommand, AppointmentResult> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clockProvider;

    public ReceiveAppointmentConfirmationUseCase(
            AppointmentRepositoryPort appointmentRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            ClockProvider clockProvider
    ) {
        this.appointmentRepository = appointmentRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.clockProvider = clockProvider;
    }

    @Override
    public AppointmentResult execute(AppointmentConfirmationCommand command) {
        if (command.status() != AppointmentStatus.CONFIRMADO
                && command.status() != AppointmentStatus.CANCELADO) {
            throw new BusinessRuleException(
                    "INVALID_APPOINTMENT_CONFIRMATION",
                    "A confirmação deve ser CONFIRMADO ou CANCELADO."
            );
        }

        return transactionRunner.executeInTransaction(() -> {
            Appointment appointment = appointmentRepository.findById(command.appointmentId())
                    .orElseThrow(() -> new EntityNotFoundException("Appointment", command.appointmentId()));

            if (appointment.getStatus() == command.status()) {
                return SchedulingResultMapper.toResult(appointment);
            }

            if (command.status() == AppointmentStatus.CANCELADO) {
                appointment.cancel(clockProvider.now());
            } else {
                appointment.update(
                        appointment.getTimeSlot(),
                        AppointmentStatus.CONFIRMADO,
                        appointment.getExams(),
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
