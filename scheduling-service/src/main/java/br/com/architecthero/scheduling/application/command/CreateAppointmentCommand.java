package br.com.architecthero.scheduling.application.command;

import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.vo.ExamResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record CreateAppointmentCommand(
        UUID doctorId,
        Specialty specialty,
        UUID unitId,
        LocalDateTime appointmentDateTime,
        UUID patientId,
        String patientEmail,
        String patientPhone,
        String beneficiaryName,
        List<ExamResult> exams
) {
}
