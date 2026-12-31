package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.QueryUseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.SecurityContextPort;

import java.util.List;

/**
 * Lista todos os usuários. Permitido apenas para MEDICO e ENFERMEIRA.
 */
public class ListUsersUseCase implements QueryUseCase<List<UserResult>> {

    private final UserRepository userRepository;
    private final SecurityContextPort securityContext;

    public ListUsersUseCase(UserRepository userRepository, SecurityContextPort securityContext) {
        this.userRepository = userRepository;
        this.securityContext = securityContext;
    }

    @Override
    public List<UserResult> execute() {
        securityContext.requireCurrentUser().requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA);
        return userRepository.findAll().stream().map(UserResult::from).toList();
    }
}
