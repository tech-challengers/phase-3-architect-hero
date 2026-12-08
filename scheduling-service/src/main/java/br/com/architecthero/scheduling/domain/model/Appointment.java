package br.com.architecthero.scheduling.domain.model;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.ExamResult;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.commons.messaging.event.AddressPayload;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.messaging.event.ExamResultPayload;
import br.com.architecthero.scheduling.domain.event.AppointmentDomainEvent;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class Appointment extends AggregateRoot<UuidId> {

    private TimeSlot timeSlot;
    private AppointmentStatus status;
    private final UUID doctorId;
    private final String doctorName;
    private final Specialty specialty;
    private final UUID unitId;
    private final String unitName;
    private final Email unitContactEmail;
    private final Address unitAddress;
    private final UUID patientId;
    private final String patientName;
    private final Email patientEmail;
    private final PhoneNumber patientPhone;
    private final FullName beneficiaryName;
    private List<ExamResult> exams;

    private Appointment(
            UuidId id,
            TimeSlot timeSlot,
            AppointmentStatus status,
            UUID doctorId,
            String doctorName,
            Specialty specialty,
            UUID unitId,
            String unitName,
            Email unitContactEmail,
            Address unitAddress,
            UUID patientId,
            String patientName,
            Email patientEmail,
            PhoneNumber patientPhone,
            FullName beneficiaryName,
            List<ExamResult> exams,
            Instant createdAt,
            Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.timeSlot = Objects.requireNonNull(timeSlot, "timeSlot must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.doctorId = Objects.requireNonNull(doctorId, "doctorId must not be null");
        this.doctorName = Objects.requireNonNull(doctorName, "doctorName must not be null");
        this.specialty = Objects.requireNonNull(specialty, "specialty must not be null");
        this.unitId = Objects.requireNonNull(unitId, "unitId must not be null");
        this.unitName = Objects.requireNonNull(unitName, "unitName must not be null");
        this.unitContactEmail = Objects.requireNonNull(unitContactEmail, "unitContactEmail must not be null");
        this.unitAddress = Objects.requireNonNull(unitAddress, "unitAddress must not be null");
        this.patientId = Objects.requireNonNull(patientId, "patientId must not be null");
        this.patientName = Objects.requireNonNull(patientName, "patientName must not be null");
        this.patientEmail = Objects.requireNonNull(patientEmail, "patientEmail must not be null");
        this.patientPhone = Objects.requireNonNull(patientPhone, "patientPhone must not be null");
        this.beneficiaryName = Objects.requireNonNull(beneficiaryName, "beneficiaryName must not be null");
        this.exams = exams == null ? List.of() : List.copyOf(exams);
    }

    public static Appointment schedule(
            TimeSlot timeSlot,
            Doctor doctor,
            Specialty requestedSpecialty,
            CareUnit unit,
            UUID patientId,
            String patientName,
            Email patientEmail,
            PhoneNumber patientPhone,
            FullName beneficiaryName,
            List<ExamResult> exams,
            LocalDateTime currentLocalDateTime,
            Instant now
    ) {
        Objects.requireNonNull(doctor, "doctor must not be null");
        Objects.requireNonNull(unit, "unit must not be null");
        Objects.requireNonNull(requestedSpecialty, "requestedSpecialty must not be null");
        Objects.requireNonNull(timeSlot, "timeSlot must not be null");

        if (!doctor.isActive()) {
            throw new BusinessRuleException(
                    "DOCTOR_INACTIVE",
                    "Não é possível agendar com um médico desativado.",
                    Map.of("doctorId", doctor.getId().toString())
            );
        }
        if (!unit.isActive()) {
            throw new BusinessRuleException(
                    "UNIT_INACTIVE",
                    "Não é possível agendar em uma unidade de atendimento desativada.",
                    Map.of("unitId", unit.getId().toString())
            );
        }
        if (!doctor.getUnitId().equals(unit.getId().value())) {
            throw new BusinessRuleException(
                    "DOCTOR_NOT_IN_UNIT",
                    "O médico selecionado não atende na unidade informada.",
                    Map.of("doctorId", doctor.getId().toString(), "unitId", unit.getId().toString())
            );
        }
        if (doctor.getSpecialty() != requestedSpecialty) {
            throw new BusinessRuleException(
                    "SPECIALTY_MISMATCH",
                    "A especialidade informada não corresponde à especialidade do médico.",
                    Map.of("doctorSpecialty", doctor.getSpecialty().name(), "requestedSpecialty", requestedSpecialty.name())
            );
        }

        timeSlot.validateForScheduling();
        timeSlot.validateNotInPast(currentLocalDateTime);

        Instant timestamp = now != null ? now : Instant.now();
        String resolvedPatientName = (patientName == null || patientName.isBlank())
                ? beneficiaryName.value()
                : patientName.trim();

        Appointment appointment = new Appointment(
                UuidId.generate(),
                timeSlot,
                AppointmentStatus.AGENDADO,
                doctor.getId().value(),
                doctor.getName().value(),
                doctor.getSpecialty(),
                unit.getId().value(),
                unit.getName().value(),
                unit.getContactEmail(),
                unit.getAddress(),
                patientId,
                resolvedPatientName,
                patientEmail,
                patientPhone,
                beneficiaryName,
                exams,
                timestamp,
                timestamp
        );
        appointment.registerEvent(
                appointment.buildDomainEvent(EventTypes.APPOINTMENT_CREATED, EventOperation.CREATED, timestamp)
        );
        return appointment;
    }

    public static Appointment reconstitute(
            UUID id,
            TimeSlot timeSlot,
            AppointmentStatus status,
            UUID doctorId,
            String doctorName,
            Specialty specialty,
            UUID unitId,
            String unitName,
            Email unitContactEmail,
            Address unitAddress,
            UUID patientId,
            String patientName,
            Email patientEmail,
            PhoneNumber patientPhone,
            FullName beneficiaryName,
            List<ExamResult> exams,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new Appointment(
                new UuidId(id),
                timeSlot,
                status,
                doctorId,
                doctorName,
                specialty,
                unitId,
                unitName,
                unitContactEmail,
                unitAddress,
                patientId,
                patientName,
                patientEmail,
                patientPhone,
                beneficiaryName,
                exams,
                createdAt,
                updatedAt
        );
    }

    public void update(
            TimeSlot newTimeSlot,
            AppointmentStatus newStatus,
            List<ExamResult> newExams,
            LocalDateTime currentLocalDateTime,
            Instant now
    ) {
        Objects.requireNonNull(newTimeSlot, "newTimeSlot must not be null");
        Objects.requireNonNull(newStatus, "newStatus must not be null");

        if (this.status == AppointmentStatus.CANCELADO || this.status == AppointmentStatus.CONCLUIDO) {
            throw new BusinessRuleException(
                    "APPOINTMENT_TERMINAL_STATUS",
                    "Não é possível alterar um agendamento já " + this.status.name() + ".",
                    Map.of("appointmentId", getId().toString(), "currentStatus", this.status.name())
            );
        }

        validateStatusTransition(this.status, newStatus);
        newTimeSlot.validateForScheduling();
        if (!newTimeSlot.equals(this.timeSlot)) {
            newTimeSlot.validateNotInPast(currentLocalDateTime);
        }

        Instant timestamp = now != null ? now : Instant.now();
        this.timeSlot = newTimeSlot;
        this.status = newStatus;
        this.exams = newExams == null ? List.of() : List.copyOf(newExams);
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.APPOINTMENT_UPDATED, EventOperation.UPDATED, timestamp));
    }

    public void cancel(Instant now) {
        if (this.status == AppointmentStatus.CANCELADO) {
            throw new BusinessRuleException(
                    "APPOINTMENT_ALREADY_CANCELLED",
                    "O agendamento já foi cancelado.",
                    Map.of("appointmentId", getId().toString())
            );
        }
        if (this.status == AppointmentStatus.CONCLUIDO) {
            throw new BusinessRuleException(
                    "CANNOT_CANCEL_COMPLETED_APPOINTMENT",
                    "Não é possível cancelar uma consulta já concluída.",
                    Map.of("appointmentId", getId().toString())
            );
        }
        Instant timestamp = now != null ? now : Instant.now();
        this.status = AppointmentStatus.CANCELADO;
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.APPOINTMENT_DELETED, EventOperation.DELETED, timestamp));
    }

    public boolean isActive() {
        return this.status != AppointmentStatus.CANCELADO;
    }

    private static final Map<AppointmentStatus, java.util.Set<AppointmentStatus>> ALLOWED_TRANSITIONS = buildAllowedTransitions();

    private static Map<AppointmentStatus, java.util.Set<AppointmentStatus>> buildAllowedTransitions() {
        Map<AppointmentStatus, java.util.Set<AppointmentStatus>> transitions = new java.util.EnumMap<>(AppointmentStatus.class);
        transitions.put(AppointmentStatus.AGENDADO, java.util.EnumSet.of(
                AppointmentStatus.CONFIRMADO,
                AppointmentStatus.CANCELADO,
                AppointmentStatus.CONCLUIDO,
                AppointmentStatus.NAO_COMPARECEU
        ));
        transitions.put(AppointmentStatus.CONFIRMADO, java.util.EnumSet.of(
                AppointmentStatus.CANCELADO,
                AppointmentStatus.CONCLUIDO,
                AppointmentStatus.NAO_COMPARECEU
        ));
        transitions.put(AppointmentStatus.NAO_COMPARECEU, java.util.EnumSet.of(
                AppointmentStatus.CANCELADO
        ));
        transitions.put(AppointmentStatus.CANCELADO, java.util.EnumSet.noneOf(AppointmentStatus.class));
        transitions.put(AppointmentStatus.CONCLUIDO, java.util.EnumSet.noneOf(AppointmentStatus.class));
        return java.util.Collections.unmodifiableMap(transitions);
    }

    private static void validateStatusTransition(AppointmentStatus current, AppointmentStatus target) {
        if (current == target) {
            return;
        }
        boolean allowed = ALLOWED_TRANSITIONS.getOrDefault(current, java.util.Set.of()).contains(target);
        if (!allowed) {
            throw new BusinessRuleException(
                    "INVALID_STATUS_TRANSITION",
                    "Transição de status inválida de " + current.name() + " para " + target.name() + ".",
                    Map.of("from", current.name(), "to", target.name())
            );
        }
    }

    private AppointmentDomainEvent buildDomainEvent(String eventType, EventOperation operation, Instant occurredOn) {
        List<ExamResultPayload> examPayloads = exams.stream()
                .map(ExamResultPayload::from)
                .toList();
        AppointmentEventPayload payload = new AppointmentEventPayload(
                getId().value(),
                timeSlot.dateTime(),
                status,
                doctorId,
                doctorName,
                specialty,
                unitId,
                unitName,
                unitContactEmail.value(),
                AddressPayload.from(unitAddress),
                patientId,
                patientName,
                patientEmail.value(),
                patientPhone.value(),
                beneficiaryName.value(),
                examPayloads,
                operation
        );
        return new AppointmentDomainEvent(
                UuidGenerator.generate(),
                occurredOn,
                eventType,
                getId().toString(),
                operation,
                payload
        );
    }

    public TimeSlot getTimeSlot() {
        return timeSlot;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public UUID getDoctorId() {
        return doctorId;
    }

    public String getDoctorName() {
        return doctorName;
    }

    public Specialty getSpecialty() {
        return specialty;
    }

    public UUID getUnitId() {
        return unitId;
    }

    public String getUnitName() {
        return unitName;
    }

    public Email getUnitContactEmail() {
        return unitContactEmail;
    }

    public Address getUnitAddress() {
        return unitAddress;
    }

    public UUID getPatientId() {
        return patientId;
    }

    public String getPatientName() {
        return patientName;
    }

    public Email getPatientEmail() {
        return patientEmail;
    }

    public PhoneNumber getPatientPhone() {
        return patientPhone;
    }

    public FullName getBeneficiaryName() {
        return beneficiaryName;
    }

    public List<ExamResult> getExams() {
        return exams;
    }
}
