package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;

import java.util.UUID;

/**
 * Busca um usuário por ID. MEDICO e ENFERMEIRA veem qualquer usuário;
 * PACIENTE só consegue ver o próprio cadastro.
 */
public class GetUserByIdUseCase implements UseCase<UUID, UserResult> {

    private final UserRepository userRepository;
    private final SecurityContextPort securityContext;

    public GetUserByIdUseCase(UserRepository userRepository, SecurityContextPort securityContext) {
        this.userRepository = userRepository;
        this.securityContext = securityContext;
    }

    @Override
    public UserResult execute(UUID userId) {
        AuthenticatedUser actor = securityContext.requireCurrentUser();
        if (actor.isPatient() && !actor.userId().equals(userId)) {
            throw new ForbiddenException("Patients can only access their own data");
        }
        return userRepository.findById(new UuidId(userId))
                .map(UserResult::from)
                .orElseThrow(() -> new EntityNotFoundException("User", userId));
    }
}
