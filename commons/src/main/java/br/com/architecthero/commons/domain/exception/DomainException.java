package br.com.architecthero.commons.domain.exception;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * Exceção base para todos os erros de domínio e regras de negócio.
 * Mantém o domínio desacoplado de códigos HTTP ou frameworks web.
 */
public abstract class DomainException extends RuntimeException {

    private final String code;
    private final Map<String, Object> details;

    protected DomainException(String code, String message) {
        this(code, message, Collections.emptyMap(), null);
    }

    protected DomainException(String code, String message, Map<String, Object> details) {
        this(code, message, details, null);
    }

    protected DomainException(String code, String message, Throwable cause) {
        this(code, message, Collections.emptyMap(), cause);
    }

    protected DomainException(String code, String message, Map<String, Object> details, Throwable cause) {
        super(Objects.requireNonNull(message, "message must not be null"), cause);
        this.code = Objects.requireNonNull(code, "code must not be null");
        this.details = details == null ? Collections.emptyMap() : Map.copyOf(details);
    }

    public String getCode() {
        return code;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}
