package br.com.architecthero.commons.domain.exception;

/**
 * Lançada quando o usuário não está autenticado ou as credenciais são inválidas.
 */
public class UnauthorizedException extends DomainException {

    public UnauthorizedException(String message) {
        super("UNAUTHORIZED", message);
    }

    public UnauthorizedException(String code, String message) {
        super(code, message);
    }
}
