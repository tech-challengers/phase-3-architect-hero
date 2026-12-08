package br.com.architecthero.scheduling.domain.model;

import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.messaging.event.DoctorEventPayload;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.scheduling.domain.event.DoctorDomainEvent;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public class Doctor extends AggregateRoot<UuidId> {

    private final UUID userId;
    private FullName name;
    private Email email;
    private PhoneNumber phone;
    private final String crm;
    private Specialty specialty;
    private UUID unitId;
    private boolean active;

    private Doctor(
            UuidId id,
            UUID userId,
            FullName name,
            Email email,
            PhoneNumber phone,
            String crm,
            Specialty specialty,
            UUID unitId,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.userId = userId;
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        this.crm = normalizeCrm(crm);
        this.specialty = Objects.requireNonNull(specialty, "specialty must not be null");
        this.unitId = Objects.requireNonNull(unitId, "unitId must not be null");
        this.active = active;
    }

    public static Doctor create(
            UUID userId,
            FullName name,
            Email email,
            PhoneNumber phone,
            String crm,
            Specialty specialty,
            UUID unitId,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        Doctor doctor = new Doctor(
                UuidId.generate(),
                userId,
                name,
                email,
                phone,
                crm,
                specialty,
                unitId,
                true,
                timestamp,
                timestamp
        );
        doctor.registerEvent(doctor.buildDomainEvent(EventTypes.DOCTOR_CREATED, EventOperation.CREATED, timestamp));
        return doctor;
    }

    public static Doctor reconstitute(
            UUID id,
            UUID userId,
            FullName name,
            Email email,
            PhoneNumber phone,
            String crm,
            Specialty specialty,
            UUID unitId,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new Doctor(
                new UuidId(id),
                userId,
                name,
                email,
                phone,
                crm,
                specialty,
                unitId,
                active,
                createdAt,
                updatedAt
        );
    }

    public void update(
            FullName name,
            Email email,
            PhoneNumber phone,
            Specialty specialty,
            UUID unitId,
            boolean active,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        this.specialty = Objects.requireNonNull(specialty, "specialty must not be null");
        this.unitId = Objects.requireNonNull(unitId, "unitId must not be null");
        this.active = active;
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.DOCTOR_UPDATED, EventOperation.UPDATED, timestamp));
    }

    public void deactivate(Instant now) {
        if (!this.active) {
            throw new BusinessRuleException(
                    "DOCTOR_ALREADY_INACTIVE",
                    "O médico já está desativado."
            );
        }
        Instant timestamp = now != null ? now : Instant.now();
        this.active = false;
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.DOCTOR_DELETED, EventOperation.DELETED, timestamp));
    }

    private static String normalizeCrm(String rawCrm) {
        if (rawCrm == null || rawCrm.isBlank()) {
            throw new ValidationException("INVALID_CRM", "CRM must not be blank");
        }
        String normalized = rawCrm.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() < 4 || normalized.length() > 30) {
            throw new ValidationException("INVALID_CRM", "CRM length must be between 4 and 30 characters");
        }
        return normalized;
    }

    private DoctorDomainEvent buildDomainEvent(String eventType, EventOperation operation, Instant occurredOn) {
        DoctorEventPayload payload = new DoctorEventPayload(
                getId().value(),
                userId,
                name.value(),
                email.value(),
                phone.value(),
                crm,
                specialty,
                active,
                operation
        );
        return new DoctorDomainEvent(
                UuidGenerator.generate(),
                occurredOn,
                eventType,
                getId().toString(),
                operation,
                payload
        );
    }

    public UUID getUserId() {
        return userId;
    }

    public FullName getName() {
        return name;
    }

    public Email getEmail() {
        return email;
    }

    public PhoneNumber getPhone() {
        return phone;
    }

    public String getCrm() {
        return crm;
    }

    public Specialty getSpecialty() {
        return specialty;
    }

    public UUID getUnitId() {
        return unitId;
    }

    public boolean isActive() {
        return active;
    }
}
