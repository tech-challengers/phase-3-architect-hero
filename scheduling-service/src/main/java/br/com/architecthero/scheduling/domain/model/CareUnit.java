package br.com.architecthero.scheduling.domain.model;

import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.messaging.event.AddressPayload;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.messaging.event.UnitEventPayload;
import br.com.architecthero.scheduling.domain.event.UnitDomainEvent;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class CareUnit extends AggregateRoot<UuidId> {

    private FullName name;
    private Email contactEmail;
    private PhoneNumber phone;
    private Address address;
    private boolean active;

    private CareUnit(
            UuidId id,
            FullName name,
            Email contactEmail,
            PhoneNumber phone,
            Address address,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        super(id, createdAt, updatedAt);
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.contactEmail = Objects.requireNonNull(contactEmail, "contactEmail must not be null");
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        this.address = Objects.requireNonNull(address, "address must not be null");
        this.active = active;
    }

    public static CareUnit create(
            FullName name,
            Email contactEmail,
            PhoneNumber phone,
            Address address,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        CareUnit unit = new CareUnit(
                UuidId.generate(),
                name,
                contactEmail,
                phone,
                address,
                true,
                timestamp,
                timestamp
        );
        unit.registerEvent(unit.buildDomainEvent(EventTypes.UNIT_CREATED, EventOperation.CREATED, timestamp));
        return unit;
    }

    public static CareUnit reconstitute(
            UUID id,
            FullName name,
            Email contactEmail,
            PhoneNumber phone,
            Address address,
            boolean active,
            Instant createdAt,
            Instant updatedAt
    ) {
        return new CareUnit(new UuidId(id), name, contactEmail, phone, address, active, createdAt, updatedAt);
    }

    public void update(
            FullName name,
            Email contactEmail,
            PhoneNumber phone,
            Address address,
            boolean active,
            Instant now
    ) {
        Instant timestamp = now != null ? now : Instant.now();
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.contactEmail = Objects.requireNonNull(contactEmail, "contactEmail must not be null");
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        this.address = Objects.requireNonNull(address, "address must not be null");
        this.active = active;
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.UNIT_UPDATED, EventOperation.UPDATED, timestamp));
    }

    public void deactivate(Instant now) {
        if (!this.active) {
            throw new BusinessRuleException(
                    "UNIT_ALREADY_INACTIVE",
                    "A unidade de atendimento já está desativada."
            );
        }
        Instant timestamp = now != null ? now : Instant.now();
        this.active = false;
        touch(timestamp);
        registerEvent(buildDomainEvent(EventTypes.UNIT_DELETED, EventOperation.DELETED, timestamp));
    }

    private UnitDomainEvent buildDomainEvent(String eventType, EventOperation operation, Instant occurredOn) {
        UnitEventPayload payload = new UnitEventPayload(
                getId().value(),
                name.value(),
                contactEmail.value(),
                phone.value(),
                AddressPayload.from(address),
                active,
                operation
        );
        return new UnitDomainEvent(
                UuidGenerator.generate(),
                occurredOn,
                eventType,
                getId().toString(),
                operation,
                payload
        );
    }

    public FullName getName() {
        return name;
    }

    public Email getContactEmail() {
        return contactEmail;
    }

    public PhoneNumber getPhone() {
        return phone;
    }

    public Address getAddress() {
        return address;
    }

    public boolean isActive() {
        return active;
    }
}
