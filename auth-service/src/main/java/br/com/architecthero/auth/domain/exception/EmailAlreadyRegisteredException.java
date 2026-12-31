package br.com.architecthero.auth.domain.exception;

import br.com.architecthero.commons.domain.exception.ConflictException;

import java.util.Map;

/**
 * Lançada quando já existe um usuário cadastrado com o mesmo e-mail.
 */
public class EmailAlreadyRegisteredException extends ConflictException {

    public EmailAlreadyRegisteredException(String email) {
        super("EMAIL_ALREADY_REGISTERED", "Email already registered: " + email, Map.of("email", email));
    }
}
