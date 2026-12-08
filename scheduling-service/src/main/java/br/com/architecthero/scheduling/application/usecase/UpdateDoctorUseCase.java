package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.UpdateDoctorCommand;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;


public class UpdateDoctorUseCase implements UseCase<UpdateDoctorCommand, DoctorResult> {

    private final DoctorRepositoryPort doctorRepository;
    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public UpdateDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.doctorRepository = doctorRepository;
        this.unitRepository = unitRepository;
        this.eventPublisher = eventPublisher;
        this.transactionRunner = transactionRunner;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public DoctorResult execute(UpdateDoctorCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);

        return transactionRunner.executeInTransaction(() -> {
            Doctor doctor = doctorRepository.findById(command.doctorId())
                    .orElseThrow(() -> new EntityNotFoundException("Doctor", command.doctorId()));
            CareUnit unit = unitRepository.findById(command.unitId())
                    .orElseThrow(() -> new EntityNotFoundException("CareUnit", command.unitId()));
            if (!unit.isActive() && command.active()) {
                throw new BusinessRuleException(
                        "UNIT_INACTIVE",
                        "Não é possível manter um médico ativo vinculado a uma unidade desativada."
                );
            }

            Email email = new Email(command.email());
            if (doctorRepository.existsByEmailIgnoreCaseAndIdNot(email.value(), doctor.getId().value())) {
                throw new ConflictException("DOCTOR_EMAIL_ALREADY_EXISTS", "Já existe outro médico cadastrado com este e-mail.");
            }

            doctor.update(
                    new FullName(command.name()),
                    email,
                    new PhoneNumber(command.phone()),
                    command.specialty(),
                    unit.getId().value(),
                    command.active(),
                    clockProvider.now()
            );

            Doctor saved = doctorRepository.save(doctor);
            eventPublisher.publishAll(doctor.pullDomainEvents());
            return SchedulingResultMapper.toResult(saved);
        });
    }
}
