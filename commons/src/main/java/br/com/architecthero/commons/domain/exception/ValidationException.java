package br.com.architecthero.commons.domain.exception;

import java.util.Map;

/**
 * Lançada quando um Value Object ou entidade recebe dados sintaticamente inválidos.
 */
public class ValidationException extends DomainException {

    public ValidationException(String code, String message) {
        super(code, message);
    }

    public ValidationException(String code, String message, Map<String, Object> details) {
        super(code, message, details);
    }
}
