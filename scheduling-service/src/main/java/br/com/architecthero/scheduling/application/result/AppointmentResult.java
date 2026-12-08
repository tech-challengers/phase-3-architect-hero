package br.com.architecthero.scheduling.application.result;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.ExamResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record AppointmentResult(
        UUID id,
        LocalDateTime appointmentDateTime,
        AppointmentStatus status,
        UUID doctorId,
        String doctorName,
        Specialty specialty,
        UUID unitId,
        String unitName,
        String unitContactEmail,
        Address unitAddress,
        UUID patientId,
        String patientEmail,
        String patientPhone,
        String beneficiaryName,
        List<ExamResult> exams
) {
}
