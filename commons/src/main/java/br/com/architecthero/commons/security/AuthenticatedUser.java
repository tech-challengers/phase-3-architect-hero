package br.com.architecthero.commons.security;

import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.ValidationException;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/**
 * Representação imutável do usuário autenticado na camada de Aplicação,
 * independente do Spring Security {@code SecurityContextHolder}.
 */
public record AuthenticatedUser(
        UUID userId,
        String name,
        String email,
        UserRole role
) {

    public AuthenticatedUser {
        Objects.requireNonNull(userId, "userId must not be null");
        if (name == null || name.isBlank()) {
            throw new ValidationException("INVALID_PRINCIPAL", "name must not be blank");
        }
        if (email == null || email.isBlank()) {
            throw new ValidationException("INVALID_PRINCIPAL", "email must not be blank");
        }
        Objects.requireNonNull(role, "role must not be null");
    }

    public boolean hasRole(UserRole expectedRole) {
        return this.role == expectedRole;
    }

    public boolean hasAnyRole(UserRole... expectedRoles) {
        if (expectedRoles == null || expectedRoles.length == 0) {
            return false;
        }
        return Arrays.stream(expectedRoles).anyMatch(this::hasRole);
    }

    public void requireAnyRole(UserRole... expectedRoles) {
        if (!hasAnyRole(expectedRoles)) {
            throw new ForbiddenException(
                    "Access denied for role " + role.name() + ". Required: " + Arrays.toString(expectedRoles)
            );
        }
    }

    public boolean isDoctor() {
        return role == UserRole.MEDICO;
    }

    public boolean isNurse() {
        return role == UserRole.ENFERMEIRA;
    }

    public boolean isPatient() {
        return role == UserRole.PACIENTE;
    }
}
