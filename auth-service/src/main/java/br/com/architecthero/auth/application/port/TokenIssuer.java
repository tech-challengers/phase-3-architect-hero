package br.com.architecthero.auth.application.port;

import br.com.architecthero.auth.domain.model.User;

/**
 * Porta de saída para emissão de tokens de acesso (implementada com JWT na infraestrutura).
 */
public interface TokenIssuer {

    IssuedToken issueAccessToken(User user);

    record IssuedToken(String value, long expiresInSeconds) {
    }
}
