package br.com.architecthero.auth.support;

import br.com.architecthero.auth.domain.model.PasswordHash;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.security.AuthenticatedUser;

import java.time.Instant;
import java.time.LocalDate;

public final class TestUsers {

    public static final Instant NOW = Instant.parse("2026-06-01T12:00:00Z");

    private TestUsers() {
    }

    /** Usuário já persistido (sem eventos pendentes). */
    public static User existing(String email, UserRole role) {
        User user = User.register(
                new FullName("Usuario " + role.name()),
                new Email(email),
                new PasswordHash("hashed:Senha@123"),
                role,
                LocalDate.of(1990, 5, 20),
                MaritalStatus.SOLTEIRO,
                new PhoneNumber("11988887777"),
                NOW
        );
        user.clearDomainEvents();
        return user;
    }

    public static AuthenticatedUser principalOf(User user) {
        return new AuthenticatedUser(user.getId().value(), user.getName().value(),
                user.getEmail().value(), user.getRole());
    }
}
