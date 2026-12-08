package br.com.architecthero.scheduling.infrastructure.web.exception;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        Map<String, Object> details,
        List<FieldValidationError> fieldErrors
) {

    public record FieldValidationError(String field, String message) {
    }
}
