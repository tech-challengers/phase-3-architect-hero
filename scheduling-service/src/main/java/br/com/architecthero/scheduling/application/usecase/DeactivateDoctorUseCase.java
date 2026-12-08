package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.DeactivateDoctorCommand;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;


public class DeactivateDoctorUseCase implements CommandUseCase<DeactivateDoctorCommand> {

    private final DoctorRepositoryPort doctorRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public DeactivateDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.doctorRepository = doctorRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public void execute(DeactivateDoctorCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);

        transactionRunner.runInTransaction(() -> {
            Doctor doctor = doctorRepository.findById(command.doctorId())
                    .orElseThrow(() -> new EntityNotFoundException("Doctor", command.doctorId()));
            doctor.deactivate(clockProvider.now());
            doctorRepository.save(doctor);
            eventPublisher.publishAll(doctor.pullDomainEvents());
        });
    }
}
