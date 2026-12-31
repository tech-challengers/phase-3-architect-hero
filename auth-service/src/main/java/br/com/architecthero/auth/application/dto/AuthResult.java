package br.com.architecthero.auth.application.dto;

import br.com.architecthero.commons.domain.enums.UserRole;

public record AuthResult(String accessToken, String tokenType, long expiresInSeconds, UserRole role) {
}
