package br.com.architecthero.commons.security;

import br.com.architecthero.commons.domain.exception.UnauthorizedException;

import java.util.Optional;

/**
 * Porta de saída da camada de Aplicação para obter o usuário autenticado atual
 * sem acoplar Use Cases ao Spring Security.
 */
public interface SecurityContextPort {

    Optional<AuthenticatedUser> currentUser();

    default AuthenticatedUser requireCurrentUser() {
        return currentUser().orElseThrow(
                () -> new UnauthorizedException("Authentication is required to perform this action")
        );
    }
}
