package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.CancelAppointmentCommand;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;


public class CancelAppointmentUseCase implements CommandUseCase<CancelAppointmentCommand> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public CancelAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.appointmentRepository = appointmentRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public void execute(CancelAppointmentCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        transactionRunner.runInTransaction(() -> {
            Appointment appointment = appointmentRepository.findById(command.appointmentId())
                    .orElseThrow(() -> new EntityNotFoundException("Appointment", command.appointmentId()));

            if (currentUser.isPatient() && !currentUser.userId().equals(appointment.getPatientId())) {
                throw new ForbiddenException("Pacientes só podem cancelar seus próprios agendamentos.");
            }

            appointment.cancel(clockProvider.now());
            appointmentRepository.save(appointment);
            eventPublisher.publishAll(appointment.pullDomainEvents());
        });
    }
}
