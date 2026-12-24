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
import br.com.architecthero.scheduling.application.command.CreateDoctorCommand;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;

import java.util.Optional;

public class CreateDoctorUseCase implements UseCase<CreateDoctorCommand, DoctorResult> {

    private final DoctorRepositoryPort doctorRepository;
    private final CareUnitRepositoryPort unitRepository;
    private final EventPublisher eventPublisher;
    private final TransactionRunnerPort transactionRunner;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public CreateDoctorUseCase(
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
    public DoctorResult execute(CreateDoctorCommand command) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);

        return transactionRunner.executeInTransaction(() -> {
            CareUnit unit = unitRepository.findById(command.unitId())
                    .orElseThrow(() -> new EntityNotFoundException("CareUnit", command.unitId()));
            if (!unit.isActive()) {
                throw new BusinessRuleException(
                        "UNIT_INACTIVE",
                        "Não é possível vincular um médico a uma unidade desativada."
                );
            }

            Email email = new Email(command.email());
            Optional.ofNullable(command.userId())
                    .filter(doctorRepository::existsByUserId)
                    .ifPresent(_ -> {
                        throw new ConflictException(
                                "DOCTOR_USER_ALREADY_EXISTS",
                                "Já existe um médico vinculado a este usuário."
                        );
                    });
            if (doctorRepository.existsByCrmIgnoreCase(command.crm() == null ? "" : command.crm().trim())) {
                throw new ConflictException("DOCTOR_CRM_ALREADY_EXISTS", "Já existe um médico cadastrado com este CRM.");
            }
            if (doctorRepository.existsByEmailIgnoreCase(email.value())) {
                throw new ConflictException("DOCTOR_EMAIL_ALREADY_EXISTS", "Já existe um médico cadastrado com este e-mail.");
            }

            Doctor doctor = Doctor.create(
                    command.userId(),
                    new FullName(command.name()),
                    email,
                    new PhoneNumber(command.phone()),
                    command.crm(),
                    command.specialty(),
                    unit.getId().value(),
                    clockProvider.now()
            );

            Doctor saved = doctorRepository.save(doctor);
            eventPublisher.publishAll(doctor.pullDomainEvents());
            return SchedulingResultMapper.toResult(saved);
        });
    }
}
