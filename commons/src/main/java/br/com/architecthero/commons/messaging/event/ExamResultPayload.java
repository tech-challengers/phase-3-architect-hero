package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.vo.ExamResult;

import java.time.LocalDateTime;

/**
 * Payload de exames realizados e resultados trafegado nos eventos de agendamento para o Histórico.
 */
public record ExamResultPayload(
        String examName,
        String result,
        LocalDateTime performedAt,
        String notes
) {

    public static ExamResultPayload from(ExamResult exam) {
        if (exam == null) {
            return null;
        }
        return new ExamResultPayload(
                exam.examName(),
                exam.result(),
                exam.performedAt(),
                exam.notes()
        );
    }

    public ExamResult toValueObject() {
        return new ExamResult(examName, result, performedAt, notes);
    }
}
