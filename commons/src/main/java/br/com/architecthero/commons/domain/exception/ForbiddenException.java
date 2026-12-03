package br.com.architecthero.commons.domain.exception;

/**
 * Lançada quando o usuário autenticado não possui permissão (RBAC role) para executar a operação.
 */
public class ForbiddenException extends DomainException {

    public ForbiddenException(String message) {
        super("FORBIDDEN", message);
    }

    public ForbiddenException(String code, String message) {
        super(code, message);
    }
}
