package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.RegisterUserCommand;
import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.application.port.PasswordHasher;
import br.com.architecthero.auth.application.port.TransactionRunner;
import br.com.architecthero.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.architecthero.auth.domain.model.PasswordHash;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;

import java.util.Optional;

/**
 * Cadastra um novo usuário.
 *
 * <p>Regras de RBAC:
 * <ul>
 *   <li>Sem login: só pode se cadastrar como PACIENTE (autocadastro).</li>
 *   <li>ENFERMEIRA: pode cadastrar PACIENTE.</li>
 *   <li>MEDICO: pode cadastrar qualquer perfil.</li>
 * </ul>
 */
public class RegisterUserUseCase implements UseCase<RegisterUserCommand, UserResult> {

    static final int MIN_PASSWORD_LENGTH = 8;

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final EventPublisher eventPublisher;
    private final SecurityContextPort securityContext;
    private final TransactionRunner transactionRunner;
    private final ClockProvider clock;

    public RegisterUserUseCase(UserRepository userRepository, PasswordHasher passwordHasher,
                               EventPublisher eventPublisher, SecurityContextPort securityContext,
                               TransactionRunner transactionRunner, ClockProvider clock) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.eventPublisher = eventPublisher;
        this.securityContext = securityContext;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public UserResult execute(RegisterUserCommand command) {
        checkPermission(securityContext.currentUser(), command.role());
        return registerWithoutPermissionCheck(command);
    }

    /**
     * Usado internamente (ex.: criação do primeiro médico na subida da aplicação).
     */
    UserResult registerWithoutPermissionCheck(RegisterUserCommand command) {
        validatePassword(command.rawPassword());
        Email email = new Email(command.email());

        return transactionRunner.inTransaction(() -> {
            if (userRepository.existsByEmail(email)) {
                throw new EmailAlreadyRegisteredException(email.value());
            }
            User user = User.register(
                    new FullName(command.name()),
                    email,
                    new PasswordHash(passwordHasher.hash(command.rawPassword())),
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

    private static void checkPermission(Optional<AuthenticatedUser> currentUser, UserRole requestedRole) {
        if (requestedRole == null) {
            throw new ValidationException("INVALID_ROLE", "Role must not be null");
        }
        if (currentUser.isEmpty()) {
            if (requestedRole != UserRole.PACIENTE) {
                throw new ForbiddenException("Only PACIENTE accounts can be self-registered");
            }
            return;
        }
        AuthenticatedUser actor = currentUser.get();
        if (actor.isDoctor()) {
            return;
        }
        if (actor.isNurse() && requestedRole == UserRole.PACIENTE) {
            return;
        }
        throw new ForbiddenException("Role " + actor.role() + " cannot register users with role " + requestedRole);
    }

    private static void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new ValidationException("INVALID_PASSWORD",
                    "Password must have at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }
}
