package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.UpdateUserCommand;
import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.application.port.TransactionRunner;
import br.com.architecthero.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;

/**
 * Atualiza os dados de um usuário.
 *
 * <p>Regras de RBAC:
 * <ul>
 *   <li>MEDICO: atualiza qualquer usuário, inclusive o perfil (role).</li>
 *   <li>ENFERMEIRA: atualiza pacientes e o próprio cadastro, sem trocar o perfil.</li>
 *   <li>PACIENTE: atualiza apenas o próprio cadastro, sem trocar o perfil.</li>
 * </ul>
 */
public class UpdateUserUseCase implements UseCase<UpdateUserCommand, UserResult> {

    private final UserRepository userRepository;
    private final EventPublisher eventPublisher;
    private final SecurityContextPort securityContext;
    private final TransactionRunner transactionRunner;
    private final ClockProvider clock;

    public UpdateUserUseCase(UserRepository userRepository, EventPublisher eventPublisher,
                             SecurityContextPort securityContext, TransactionRunner transactionRunner,
                             ClockProvider clock) {
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.securityContext = securityContext;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public UserResult execute(UpdateUserCommand command) {
        AuthenticatedUser actor = securityContext.requireCurrentUser();
        UuidId userId = new UuidId(command.userId());
        Email newEmail = new Email(command.email());

        return transactionRunner.inTransaction(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new EntityNotFoundException("User", command.userId()));

            checkPermission(actor, user, command.role());

            if (userRepository.existsByEmailAndIdNot(newEmail, userId)) {
                throw new EmailAlreadyRegisteredException(newEmail.value());
            }

            user.update(
                    new FullName(command.name()),
                    newEmail,
                    command.role(),
                    command.birthDate(),
                    command.maritalStatus(),
                    new PhoneNumber(command.phone()),
                    clock.now()
            );
            User saved = userRepository.save(user);
            eventPublisher.publishAll(user.pullDomainEvents());
            return UserResult.from(saved);
        });
    }

    private static void checkPermission(AuthenticatedUser actor, User target, UserRole requestedRole) {
        if (actor.isDoctor()) {
            return;
        }
        if (requestedRole != target.getRole()) {
            throw new ForbiddenException("Only MEDICO can change a user's role");
        }
        boolean isSelf = actor.userId().equals(target.getId().value());
        if (isSelf) {
            return;
        }
        if (actor.isNurse() && target.getRole() == UserRole.PACIENTE) {
            return;
        }
        throw new ForbiddenException("Role " + actor.role() + " cannot update this user");
    }
}
