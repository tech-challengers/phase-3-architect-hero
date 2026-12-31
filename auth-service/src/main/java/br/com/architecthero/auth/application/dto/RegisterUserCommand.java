package br.com.architecthero.auth.application.dto;

import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;

import java.time.LocalDate;

public record RegisterUserCommand(
        String name,
        String email,
        String rawPassword,
        UserRole role,
        LocalDate birthDate,
        MaritalStatus maritalStatus,
        String phone
) {
}
