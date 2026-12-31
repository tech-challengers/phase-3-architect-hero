package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.port.TransactionRunner;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;

import java.util.UUID;

/**
 * Exclui um usuário. Permitido apenas para MEDICO, que não pode excluir a si mesmo.
 */
public class DeleteUserUseCase implements CommandUseCase<UUID> {

    private final UserRepository userRepository;
    private final EventPublisher eventPublisher;
    private final SecurityContextPort securityContext;
    private final TransactionRunner transactionRunner;
    private final ClockProvider clock;

    public DeleteUserUseCase(UserRepository userRepository, EventPublisher eventPublisher,
                             SecurityContextPort securityContext, TransactionRunner transactionRunner,
                             ClockProvider clock) {
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.securityContext = securityContext;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public void execute(UUID userId) {
        AuthenticatedUser actor = securityContext.requireCurrentUser();
        actor.requireAnyRole(UserRole.MEDICO);
        if (actor.userId().equals(userId)) {
            throw new BusinessRuleException("SELF_DELETE_NOT_ALLOWED", "Users cannot delete their own account");
        }

        transactionRunner.inTransaction(() -> {
            User user = userRepository.findById(new UuidId(userId))
                    .orElseThrow(() -> new EntityNotFoundException("User", userId));
            user.delete(clock.now());
            userRepository.delete(user);
            eventPublisher.publishAll(user.pullDomainEvents());
        });
    }
}
