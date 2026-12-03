package br.com.architecthero.commons.domain.exception;

import java.util.Map;

/**
 * Lançada quando ocorre conflito de unicidade ou estado (ex.: e-mail já cadastrado, horário já reservado).
 */
public class ConflictException extends DomainException {

    public ConflictException(String code, String message) {
        super(code, message);
    }

    public ConflictException(String code, String message, Map<String, Object> details) {
        super(code, message, details);
    }
}
