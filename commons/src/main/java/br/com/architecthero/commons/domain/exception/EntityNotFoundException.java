package br.com.architecthero.commons.domain.exception;

import java.util.Map;

/**
 * Lançada quando uma entidade ou agregado esperado não é encontrado.
 */
public class EntityNotFoundException extends DomainException {

    public EntityNotFoundException(String entityName, Object identifier) {
        super(
                "ENTITY_NOT_FOUND",
                String.format("%s not found for identifier: %s", entityName, identifier),
                Map.of("entity", entityName, "identifier", String.valueOf(identifier))
        );
    }

    public EntityNotFoundException(String code, String message, Map<String, Object> details) {
        super(code, message, details);
    }
}
