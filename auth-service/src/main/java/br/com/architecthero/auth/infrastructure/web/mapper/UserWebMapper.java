package br.com.architecthero.auth.infrastructure.web.mapper;

import br.com.architecthero.auth.application.dto.AuthResult;
import br.com.architecthero.auth.application.dto.LoginCommand;
import br.com.architecthero.auth.application.dto.RegisterUserCommand;
import br.com.architecthero.auth.application.dto.UpdateUserCommand;
import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.infrastructure.web.dto.AuthTokenResponse;
import br.com.architecthero.auth.infrastructure.web.dto.CreateUserRequest;
import br.com.architecthero.auth.infrastructure.web.dto.LoginRequest;
import br.com.architecthero.auth.infrastructure.web.dto.MaritalStatusDto;
import br.com.architecthero.auth.infrastructure.web.dto.UpdateUserRequest;
import br.com.architecthero.auth.infrastructure.web.dto.UserResponse;
import br.com.architecthero.auth.infrastructure.web.dto.UserRoleDto;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;

import java.util.UUID;

/**
 * Converte os DTOs gerados pelo OpenAPI Generator nos comandos/resultados da camada de aplicação.
 */
public final class UserWebMapper {

    private UserWebMapper() {
    }

    public static LoginCommand toCommand(LoginRequest request) {
        return new LoginCommand(request.getEmail(), request.getPassword());
    }

    public static RegisterUserCommand toCommand(CreateUserRequest request) {
        return new RegisterUserCommand(
                request.getName(),
                request.getEmail(),
                request.getPassword(),
                toDomain(request.getRole()),
                request.getBirthDate(),
                toDomain(request.getMaritalStatus()),
                request.getPhone()
        );
    }

    public static UpdateUserCommand toCommand(UUID userId, UpdateUserRequest request) {
        return new UpdateUserCommand(
                userId,
                request.getName(),
                request.getEmail(),
                toDomain(request.getRole()),
                request.getBirthDate(),
                toDomain(request.getMaritalStatus()),
                request.getPhone()
        );
    }

    public static UserResponse toResponse(UserResult result) {
        return new UserResponse()
                .id(result.id())
                .name(result.name())
                .email(result.email())
                .role(UserRoleDto.valueOf(result.role().name()))
                .birthDate(result.birthDate())
                .maritalStatus(MaritalStatusDto.valueOf(result.maritalStatus().name()))
                .phone(result.phone());
    }

    public static AuthTokenResponse toResponse(AuthResult result) {
        return new AuthTokenResponse()
                .accessToken(result.accessToken())
                .tokenType(result.tokenType())
                .expiresInSeconds(result.expiresInSeconds())
                .role(UserRoleDto.valueOf(result.role().name()));
    }

    private static UserRole toDomain(UserRoleDto dto) {
        return dto == null ? null : UserRole.valueOf(dto.name());
    }

    private static MaritalStatus toDomain(MaritalStatusDto dto) {
        return dto == null ? null : MaritalStatus.valueOf(dto.name());
    }
}
