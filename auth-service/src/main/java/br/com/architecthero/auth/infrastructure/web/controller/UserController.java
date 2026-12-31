package br.com.architecthero.auth.infrastructure.web.controller;

import br.com.architecthero.auth.application.usecase.DeleteUserUseCase;
import br.com.architecthero.auth.application.usecase.GetUserByIdUseCase;
import br.com.architecthero.auth.application.usecase.ListUsersUseCase;
import br.com.architecthero.auth.application.usecase.RegisterUserUseCase;
import br.com.architecthero.auth.application.usecase.UpdateUserUseCase;
import br.com.architecthero.auth.infrastructure.web.api.UsersApi;
import br.com.architecthero.auth.infrastructure.web.dto.CreateUserRequest;
import br.com.architecthero.auth.infrastructure.web.dto.UpdateUserRequest;
import br.com.architecthero.auth.infrastructure.web.dto.UserResponse;
import br.com.architecthero.auth.infrastructure.web.mapper.UserWebMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Implementa a interface {@link UsersApi} gerada a partir do auth-api.yaml.
 */
@RestController
public class UserController implements UsersApi {

    private final RegisterUserUseCase registerUserUseCase;
    private final ListUsersUseCase listUsersUseCase;
    private final GetUserByIdUseCase getUserByIdUseCase;
    private final UpdateUserUseCase updateUserUseCase;
    private final DeleteUserUseCase deleteUserUseCase;

    public UserController(RegisterUserUseCase registerUserUseCase, ListUsersUseCase listUsersUseCase,
                          GetUserByIdUseCase getUserByIdUseCase, UpdateUserUseCase updateUserUseCase,
                          DeleteUserUseCase deleteUserUseCase) {
        this.registerUserUseCase = registerUserUseCase;
        this.listUsersUseCase = listUsersUseCase;
        this.getUserByIdUseCase = getUserByIdUseCase;
        this.updateUserUseCase = updateUserUseCase;
        this.deleteUserUseCase = deleteUserUseCase;
    }

    @Override
    public ResponseEntity<UserResponse> createUser(CreateUserRequest createUserRequest) {
        var result = registerUserUseCase.execute(UserWebMapper.toCommand(createUserRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(UserWebMapper.toResponse(result));
    }

    @Override
    public ResponseEntity<List<UserResponse>> listUsers() {
        var users = listUsersUseCase.execute().stream().map(UserWebMapper::toResponse).toList();
        return ResponseEntity.ok(users);
    }

    @Override
    public ResponseEntity<UserResponse> getUserById(UUID userId) {
        return ResponseEntity.ok(UserWebMapper.toResponse(getUserByIdUseCase.execute(userId)));
    }

    @Override
    public ResponseEntity<UserResponse> updateUser(UUID userId, UpdateUserRequest updateUserRequest) {
        var result = updateUserUseCase.execute(UserWebMapper.toCommand(userId, updateUserRequest));
        return ResponseEntity.ok(UserWebMapper.toResponse(result));
    }

    @Override
    public ResponseEntity<Void> deleteUser(UUID userId) {
        deleteUserUseCase.execute(userId);
        return ResponseEntity.noContent().build();
    }
}
