package br.com.architecthero.auth.infrastructure.config;

import br.com.architecthero.auth.application.port.PasswordHasher;
import br.com.architecthero.auth.application.port.TokenIssuer;
import br.com.architecthero.auth.application.port.TransactionRunner;
import br.com.architecthero.auth.application.usecase.AuthenticateUserUseCase;
import br.com.architecthero.auth.application.usecase.DeleteUserUseCase;
import br.com.architecthero.auth.application.usecase.EnsureInitialDoctorUseCase;
import br.com.architecthero.auth.application.usecase.GetUserByIdUseCase;
import br.com.architecthero.auth.application.usecase.ListUsersUseCase;
import br.com.architecthero.auth.application.usecase.RegisterUserUseCase;
import br.com.architecthero.auth.application.usecase.UpdateUserUseCase;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.security.SecurityContextPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registra os casos de uso como beans do Spring. Assim a camada de aplicação
 * continua livre de anotações do framework (Clean Architecture).
 */
@Configuration
public class UseCaseConfig {

    @Bean
    public ClockProvider clockProvider() {
        return ClockProvider.systemDefault();
    }

    @Bean
    public RegisterUserUseCase registerUserUseCase(UserRepository userRepository, PasswordHasher passwordHasher,
                                                   EventPublisher eventPublisher, SecurityContextPort securityContext,
                                                   TransactionRunner transactionRunner, ClockProvider clock) {
        return new RegisterUserUseCase(userRepository, passwordHasher, eventPublisher, securityContext,
                transactionRunner, clock);
    }

    @Bean
    public EnsureInitialDoctorUseCase ensureInitialDoctorUseCase(RegisterUserUseCase registerUserUseCase,
                                                                 UserRepository userRepository) {
        return new EnsureInitialDoctorUseCase(registerUserUseCase, userRepository);
    }

    @Bean
    public AuthenticateUserUseCase authenticateUserUseCase(UserRepository userRepository,
                                                           PasswordHasher passwordHasher, TokenIssuer tokenIssuer) {
        return new AuthenticateUserUseCase(userRepository, passwordHasher, tokenIssuer);
    }

    @Bean
    public GetUserByIdUseCase getUserByIdUseCase(UserRepository userRepository, SecurityContextPort securityContext) {
        return new GetUserByIdUseCase(userRepository, securityContext);
    }

    @Bean
    public ListUsersUseCase listUsersUseCase(UserRepository userRepository, SecurityContextPort securityContext) {
        return new ListUsersUseCase(userRepository, securityContext);
    }

    @Bean
    public UpdateUserUseCase updateUserUseCase(UserRepository userRepository, EventPublisher eventPublisher,
                                               SecurityContextPort securityContext,
                                               TransactionRunner transactionRunner, ClockProvider clock) {
        return new UpdateUserUseCase(userRepository, eventPublisher, securityContext, transactionRunner, clock);
    }

    @Bean
    public DeleteUserUseCase deleteUserUseCase(UserRepository userRepository, EventPublisher eventPublisher,
                                               SecurityContextPort securityContext,
                                               TransactionRunner transactionRunner, ClockProvider clock) {
        return new DeleteUserUseCase(userRepository, eventPublisher, securityContext, transactionRunner, clock);
    }
}
