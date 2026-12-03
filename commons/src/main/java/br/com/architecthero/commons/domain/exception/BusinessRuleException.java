package br.com.architecthero.commons.domain.exception;

import java.util.Map;

/**
 * Lançada quando uma regra de negócio ou invariante de domínio é violada
 * (ex.: agendamento em final de semana, fora do horário comercial ou médico indisponível).
 */
public class BusinessRuleException extends DomainException {

    public BusinessRuleException(String code, String message) {
        super(code, message);
    }

    public BusinessRuleException(String code, String message, Map<String, Object> details) {
        super(code, message, details);
    }
}
