package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.AuthResult;
import br.com.architecthero.auth.application.dto.LoginCommand;
import br.com.architecthero.auth.application.port.PasswordHasher;
import br.com.architecthero.auth.application.port.TokenIssuer;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.exception.UnauthorizedException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.vo.Email;

/**
 * Valida e-mail e senha e emite o token JWT de acesso.
 * Sempre responde com a mesma mensagem genérica para não revelar se o e-mail existe.
 */
public class AuthenticateUserUseCase implements UseCase<LoginCommand, AuthResult> {

    private static final String TOKEN_TYPE = "Bearer";

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final TokenIssuer tokenIssuer;

    public AuthenticateUserUseCase(UserRepository userRepository, PasswordHasher passwordHasher,
                                   TokenIssuer tokenIssuer) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
    }

    @Override
    public AuthResult execute(LoginCommand command) {
        User user = findUser(command.email());
        if (command.password() == null
                || !passwordHasher.matches(command.password(), user.getPasswordHash().value())) {
            throw invalidCredentials();
        }
        TokenIssuer.IssuedToken token = tokenIssuer.issueAccessToken(user);
        return new AuthResult(token.value(), TOKEN_TYPE, token.expiresInSeconds(), user.getRole());
    }

    private User findUser(String rawEmail) {
        try {
            return userRepository.findByEmail(new Email(rawEmail)).orElseThrow(this::invalidCredentials);
        } catch (ValidationException ex) {
            throw invalidCredentials();
        }
    }

    private UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("INVALID_CREDENTIALS", "Invalid email or password");
    }
}
