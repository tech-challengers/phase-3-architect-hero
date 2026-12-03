package br.com.architecthero.commons.domain.enums;

import br.com.architecthero.commons.domain.exception.ValidationException;

import java.util.Arrays;

/**
 * Níveis de acesso (RBAC Roles) compartilhados entre Auth, Agendamento e eventos de cadastro.
 */
public enum UserRole {
    MEDICO("ROLE_MEDICO", "Médico"),
    ENFERMEIRA("ROLE_ENFERMEIRA", "Enfermeira"),
    PACIENTE("ROLE_PACIENTE", "Paciente");

    private final String authority;
    private final String displayName;

    UserRole(String authority, String displayName) {
        this.authority = authority;
        this.displayName = displayName;
    }

    public String authority() {
        return authority;
    }

    public String displayName() {
        return displayName;
    }

    public static UserRole fromAuthority(String authority) {
        if (authority == null || authority.isBlank()) {
            throw new ValidationException("INVALID_ROLE", "Role authority must not be blank");
        }
        String normalized = authority.trim().toUpperCase();
        return Arrays.stream(values())
                .filter(role -> role.authority.equals(normalized) || role.name().equals(normalized))
                .findFirst()
                .orElseThrow(() -> new ValidationException("INVALID_ROLE", "Unknown user role: " + authority));
    }
}
