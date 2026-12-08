package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.DeactivateUnitCommand;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;


public class DeactivateUnitUseCase implements CommandUseCase<DeactivateUnitCommand> {

    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public DeactivateUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.unitRepository = unitRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public void execute(DeactivateUnitCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);

        transactionRunner.runInTransaction(() -> {
            CareUnit unit = unitRepository.findById(command.unitId())
                    .orElseThrow(() -> new EntityNotFoundException("CareUnit", command.unitId()));
            unit.deactivate(clockProvider.now());
            unitRepository.save(unit);
            eventPublisher.publishAll(unit.pullDomainEvents());
        });
    }
}
