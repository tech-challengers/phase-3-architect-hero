package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.vo.ExamResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record UpdateAppointmentCommand(
        UUID appointmentId,
        LocalDateTime appointmentDateTime,
        AppointmentStatus status,
        List<ExamResult> exams
) {
}
