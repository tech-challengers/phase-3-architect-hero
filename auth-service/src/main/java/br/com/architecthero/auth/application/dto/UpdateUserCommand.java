package br.com.architecthero.auth.application.dto;

import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;

import java.time.LocalDate;
import java.util.UUID;

public record UpdateUserCommand(
        UUID userId,
        String name,
        String email,
        UserRole role,
        LocalDate birthDate,
        MaritalStatus maritalStatus,
        String phone
) {
}
