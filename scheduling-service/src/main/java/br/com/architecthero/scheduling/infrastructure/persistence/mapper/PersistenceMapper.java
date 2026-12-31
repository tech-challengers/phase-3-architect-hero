package br.com.architecthero.scheduling.infrastructure.persistence.mapper;

import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.ExamResult;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.AddressJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.AppointmentJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.CareUnitJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.DoctorJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.ExamResultEmbeddable;

import java.util.List;
import java.util.UUID;

public final class PersistenceMapper {

    private PersistenceMapper() {
    }

    public static CareUnitJpaEntity toEntity(CareUnit unit, UUID existingAddressId) {
        AddressJpaEntity addressEntity = new AddressJpaEntity();
        addressEntity.setId(existingAddressId != null ? existingAddressId : UuidGenerator.generate());
        addressEntity.setStreet(unit.getAddress().street());
        addressEntity.setNumber(unit.getAddress().number());
        addressEntity.setComplement(unit.getAddress().complement());
        addressEntity.setNeighborhood(unit.getAddress().neighborhood());
        addressEntity.setCity(unit.getAddress().city());
        addressEntity.setState(unit.getAddress().state());
        addressEntity.setZipCode(unit.getAddress().zipCode());

        CareUnitJpaEntity entity = new CareUnitJpaEntity();
        entity.setId(unit.getId().value());
        entity.setName(unit.getName().value());
        entity.setContactEmail(unit.getContactEmail().value());
        entity.setPhone(unit.getPhone().value());
        entity.setAddress(addressEntity);
        entity.setActive(unit.isActive());
        entity.setCreatedAt(unit.getCreatedAt());
        entity.setUpdatedAt(unit.getUpdatedAt());
        return entity;
    }

    public static CareUnit toDomain(CareUnitJpaEntity entity) {
        AddressJpaEntity addr = entity.getAddress();
        Address address = new Address(
                addr.getStreet(),
                addr.getNumber(),
                addr.getComplement(),
                addr.getNeighborhood(),
                addr.getCity(),
                addr.getState(),
                addr.getZipCode()
        );
        return CareUnit.reconstitute(
                entity.getId(),
                new FullName(entity.getName()),
                new Email(entity.getContactEmail()),
                new PhoneNumber(entity.getPhone()),
                address,
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public static DoctorJpaEntity toEntity(Doctor doctor) {
        DoctorJpaEntity entity = new DoctorJpaEntity();
        entity.setId(doctor.getId().value());
        entity.setUserId(doctor.getUserId());
        entity.setName(doctor.getName().value());
        entity.setEmail(doctor.getEmail().value());
        entity.setPhone(doctor.getPhone().value());
        entity.setCrm(doctor.getCrm());
        entity.setSpecialty(doctor.getSpecialty());
        entity.setUnitId(doctor.getUnitId());
        entity.setActive(doctor.isActive());
        entity.setCreatedAt(doctor.getCreatedAt());
        entity.setUpdatedAt(doctor.getUpdatedAt());
        return entity;
    }

    public static Doctor toDomain(DoctorJpaEntity entity) {
        return Doctor.reconstitute(
                entity.getId(),
                entity.getUserId(),
                new FullName(entity.getName()),
                new Email(entity.getEmail()),
                new PhoneNumber(entity.getPhone()),
                entity.getCrm(),
                entity.getSpecialty(),
                entity.getUnitId(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public static AppointmentJpaEntity toEntity(Appointment appointment) {
        AppointmentJpaEntity entity = new AppointmentJpaEntity();
        entity.setId(appointment.getId().value());
        entity.setAppointmentDateTime(appointment.getTimeSlot().dateTime());
        entity.setStatus(appointment.getStatus());
        entity.setDoctorId(appointment.getDoctorId());
        entity.setDoctorName(appointment.getDoctorName());
        entity.setSpecialty(appointment.getSpecialty());
        entity.setUnitId(appointment.getUnitId());
        entity.setUnitName(appointment.getUnitName());
        entity.setUnitContactEmail(appointment.getUnitContactEmail().value());
        entity.setUnitStreet(appointment.getUnitAddress().street());
        entity.setUnitNumber(appointment.getUnitAddress().number());
        entity.setUnitComplement(appointment.getUnitAddress().complement());
        entity.setUnitNeighborhood(appointment.getUnitAddress().neighborhood());
        entity.setUnitCity(appointment.getUnitAddress().city());
        entity.setUnitState(appointment.getUnitAddress().state());
        entity.setUnitZipCode(appointment.getUnitAddress().zipCode());
        entity.setPatientId(appointment.getPatientId());
        entity.setPatientName(appointment.getPatientName());
        entity.setPatientEmail(appointment.getPatientEmail().value());
        entity.setPatientPhone(appointment.getPatientPhone().value());
        entity.setBeneficiaryName(appointment.getBeneficiaryName().value());
        List<ExamResultEmbeddable> examEmbeddables = appointment.getExams().stream()
                .map(exam -> new ExamResultEmbeddable(
                        exam.examName(),
                        exam.result(),
                        exam.performedAt(),
                        exam.notes()
                ))
                .toList();
        entity.setExams(examEmbeddables);
        entity.setCreatedAt(appointment.getCreatedAt());
        entity.setUpdatedAt(appointment.getUpdatedAt());
        return entity;
    }

    public static Appointment toDomain(AppointmentJpaEntity entity) {
        Address unitAddress = new Address(
                entity.getUnitStreet(),
                entity.getUnitNumber(),
                entity.getUnitComplement(),
                entity.getUnitNeighborhood(),
                entity.getUnitCity(),
                entity.getUnitState(),
                entity.getUnitZipCode()
        );
        List<ExamResult> exams = entity.getExams() == null ? List.of() : entity.getExams().stream()
                .map(e -> new ExamResult(e.getExamName(), e.getResult(), e.getPerformedAt(), e.getNotes()))
                .toList();

        return Appointment.reconstitute(
                entity.getId(),
                new TimeSlot(entity.getAppointmentDateTime()),
                entity.getStatus(),
                entity.getDoctorId(),
                entity.getDoctorName(),
                entity.getSpecialty(),
                entity.getUnitId(),
                entity.getUnitName(),
                new Email(entity.getUnitContactEmail()),
                unitAddress,
                entity.getPatientId(),
                entity.getPatientName(),
                new Email(entity.getPatientEmail()),
                new PhoneNumber(entity.getPatientPhone()),
                new FullName(entity.getBeneficiaryName()),
                exams,
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
