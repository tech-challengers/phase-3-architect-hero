package br.com.architecthero.auth.infrastructure.web.controller;

import br.com.architecthero.auth.application.usecase.AuthenticateUserUseCase;
import br.com.architecthero.auth.infrastructure.web.api.AuthApi;
import br.com.architecthero.auth.infrastructure.web.dto.AuthTokenResponse;
import br.com.architecthero.auth.infrastructure.web.dto.LoginRequest;
import br.com.architecthero.auth.infrastructure.web.mapper.UserWebMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Implementa a interface {@link AuthApi} gerada a partir do auth-api.yaml.
 */
@RestController
public class AuthController implements AuthApi {

    private final AuthenticateUserUseCase authenticateUserUseCase;

    public AuthController(AuthenticateUserUseCase authenticateUserUseCase) {
        this.authenticateUserUseCase = authenticateUserUseCase;
    }

    @Override
    public ResponseEntity<AuthTokenResponse> login(LoginRequest loginRequest) {
        var result = authenticateUserUseCase.execute(UserWebMapper.toCommand(loginRequest));
        return ResponseEntity.ok(UserWebMapper.toResponse(result));
    }
}
