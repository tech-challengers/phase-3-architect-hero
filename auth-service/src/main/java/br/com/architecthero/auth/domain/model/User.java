package br.com.architecthero.auth.domain.model;

import br.com.architecthero.auth.domain.event.UserChangedEvent;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.AggregateRoot;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate Root de usuário da plataforma (MÉDICO, ENFERMEIRA ou PACIENTE).
 *
 * <p>Toda mudança de estado registra um {@link UserChangedEvent}, que a camada de aplicação
 * grava na tabela Outbox na mesma transação.
 */
public final class User extends AggregateRoot<UuidId> {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private FullName name;
    private Email email;
    private PasswordHash passwordHash;
    private UserRole role;
    private LocalDate birthDate;
    private MaritalStatus maritalStatus;
    private PhoneNumber phone;

    private User(UuidId id, FullName name, Email email, PasswordHash passwordHash, UserRole role,
                 LocalDate birthDate, MaritalStatus maritalStatus, PhoneNumber phone,
                 Instant createdAt, Instant updatedAt) {
        super(id, createdAt, updatedAt);
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        this.role = requireRole(role);
        this.birthDate = requireBirthDate(birthDate, createdAt);
        this.maritalStatus = requireMaritalStatus(maritalStatus);
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
    }

    /**
     * Cria um novo usuário e registra o evento {@code USER_CREATED}.
     */
    public static User register(FullName name, Email email, PasswordHash passwordHash, UserRole role,
                                LocalDate birthDate, MaritalStatus maritalStatus, PhoneNumber phone,
                                Instant now) {
        User user = new User(UuidId.generate(), name, email, passwordHash, role,
                birthDate, maritalStatus, phone, now, now);
        user.registerChange(EventOperation.CREATED, now);
        return user;
    }

    /**
     * Reconstrói um usuário já persistido (sem emitir eventos).
     */
    public static User restore(UuidId id, FullName name, Email email, PasswordHash passwordHash, UserRole role,
                               LocalDate birthDate, MaritalStatus maritalStatus, PhoneNumber phone,
                               Instant createdAt, Instant updatedAt) {
        return new User(id, name, email, passwordHash, role, birthDate, maritalStatus, phone,
                createdAt, updatedAt);
    }

    /**
     * Atualiza os dados cadastrais e registra o evento {@code USER_UPDATED}.
     */
    public void update(FullName name, Email email, UserRole role, LocalDate birthDate,
                       MaritalStatus maritalStatus, PhoneNumber phone, Instant now) {
        this.name = Objects.requireNonNull(name, "name must not be null");
        this.email = Objects.requireNonNull(email, "email must not be null");
        this.role = requireRole(role);
        this.birthDate = requireBirthDate(birthDate, now);
        this.maritalStatus = requireMaritalStatus(maritalStatus);
        this.phone = Objects.requireNonNull(phone, "phone must not be null");
        touch(now);
        registerChange(EventOperation.UPDATED, now);
    }

    /**
     * Marca o usuário para exclusão e registra o evento {@code USER_DELETED}.
     */
    public void delete(Instant now) {
        registerChange(EventOperation.DELETED, now);
    }

    private void registerChange(EventOperation operation, Instant now) {
        registerEvent(new UserChangedEvent(
                UUID.randomUUID(),
                now,
                operation,
                getId().value(),
                name.value(),
                email.value(),
                phone.value(),
                birthDate,
                maritalStatus,
                role
        ));
    }

    private static UserRole requireRole(UserRole role) {
        if (role == null) {
            throw new ValidationException("INVALID_ROLE", "Role must not be null");
        }
        return role;
    }

    private static MaritalStatus requireMaritalStatus(MaritalStatus maritalStatus) {
        if (maritalStatus == null) {
            throw new ValidationException("INVALID_MARITAL_STATUS", "Marital status must not be null");
        }
        return maritalStatus;
    }

    private static LocalDate requireBirthDate(LocalDate birthDate, Instant reference) {
        if (birthDate == null) {
            throw new ValidationException("INVALID_BIRTH_DATE", "Birth date must not be null");
        }
        LocalDate today = LocalDate.ofInstant(reference != null ? reference : Instant.now(), ZONE);
        if (birthDate.isAfter(today)) {
            throw new ValidationException("INVALID_BIRTH_DATE", "Birth date must not be in the future");
        }
        return birthDate;
    }

    public FullName getName() {
        return name;
    }

    public Email getEmail() {
        return email;
    }

    public PasswordHash getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public MaritalStatus getMaritalStatus() {
        return maritalStatus;
    }

    public PhoneNumber getPhone() {
        return phone;
    }
}
