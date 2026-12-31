package br.com.architecthero.scheduling.application.mapper;

import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;

public final class SchedulingResultMapper {

    private SchedulingResultMapper() {
    }

    public static AppointmentResult toResult(Appointment appointment) {
        return new AppointmentResult(
                appointment.getId().value(),
                appointment.getTimeSlot().dateTime(),
                appointment.getStatus(),
                appointment.getDoctorId(),
                appointment.getDoctorName(),
                appointment.getSpecialty(),
                appointment.getUnitId(),
                appointment.getUnitName(),
                appointment.getUnitContactEmail().value(),
                appointment.getUnitAddress(),
                appointment.getPatientId(),
                appointment.getPatientEmail().value(),
                appointment.getPatientPhone().value(),
                appointment.getBeneficiaryName().value(),
                appointment.getExams()
        );
    }

    public static DoctorResult toResult(Doctor doctor) {
        return new DoctorResult(
                doctor.getId().value(),
                doctor.getUserId(),
                doctor.getName().value(),
                doctor.getEmail().value(),
                doctor.getPhone().value(),
                doctor.getCrm(),
                doctor.getSpecialty(),
                doctor.getUnitId(),
                doctor.isActive()
        );
    }

    public static UnitResult toResult(CareUnit unit) {
        return new UnitResult(
                unit.getId().value(),
                unit.getName().value(),
                unit.getContactEmail().value(),
                unit.getPhone().value(),
                unit.getAddress(),
                unit.isActive()
        );
    }
}
