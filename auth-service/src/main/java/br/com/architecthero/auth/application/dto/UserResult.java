package br.com.architecthero.auth.application.dto;

import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Visão de leitura do usuário devolvida pelos casos de uso (nunca expõe a senha).
 */
public record UserResult(
        UUID id,
        String name,
        String email,
        UserRole role,
        LocalDate birthDate,
        MaritalStatus maritalStatus,
        String phone
) {

    public static UserResult from(User user) {
        return new UserResult(
                user.getId().value(),
                user.getName().value(),
                user.getEmail().value(),
                user.getRole(),
                user.getBirthDate(),
                user.getMaritalStatus(),
                user.getPhone().value()
        );
    }
}
