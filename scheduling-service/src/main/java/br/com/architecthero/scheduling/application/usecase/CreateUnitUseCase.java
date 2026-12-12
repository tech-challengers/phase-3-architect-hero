package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.CreateUnitCommand;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;


public class CreateUnitUseCase implements UseCase<CreateUnitCommand, UnitResult> {

    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public CreateUnitUseCase(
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
    public UnitResult execute(CreateUnitCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);

        return transactionRunner.executeInTransaction(() -> {
            FullName unitName = new FullName(command.name());
            if (unitRepository.existsByNameIgnoreCase(unitName.value())) {
                throw new ConflictException(
                        "UNIT_NAME_ALREADY_EXISTS",
                        "Já existe uma unidade de atendimento cadastrada com este nome."
                );
            }

            CareUnit unit = CareUnit.create(
                    unitName,
                    new Email(command.contactEmail()),
                    new PhoneNumber(command.phone()),
                    command.address(),
                    clockProvider.now()
            );

            CareUnit saved = unitRepository.save(unit);
            eventPublisher.publishAll(unit.pullDomainEvents());
            return SchedulingResultMapper.toResult(saved);
        });
    }
}
