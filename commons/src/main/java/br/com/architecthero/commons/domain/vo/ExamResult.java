package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.ValueObject;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Value Object que representa um exame realizado e seu resultado associado a uma consulta.
 */
public record ExamResult(
        String examName,
        String result,
        LocalDateTime performedAt,
        String notes
) implements ValueObject {

    public ExamResult {
        if (examName == null || examName.isBlank()) {
            throw new ValidationException("INVALID_EXAM_RESULT", "examName must not be blank");
        }
        if (result == null || result.isBlank()) {
            throw new ValidationException("INVALID_EXAM_RESULT", "result must not be blank");
        }
        Objects.requireNonNull(performedAt, "performedAt must not be null");
        examName = examName.trim();
        result = result.trim();
        notes = notes == null || notes.isBlank() ? null : notes.trim();
    }
}
