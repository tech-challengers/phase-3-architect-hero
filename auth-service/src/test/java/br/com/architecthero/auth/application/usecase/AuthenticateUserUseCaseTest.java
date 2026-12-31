package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.AuthResult;
import br.com.architecthero.auth.application.dto.LoginCommand;
import br.com.architecthero.auth.support.InMemoryUserRepository;
import br.com.architecthero.auth.support.TestDoubles.FakePasswordHasher;
import br.com.architecthero.auth.support.TestDoubles.FakeTokenIssuer;
import br.com.architecthero.auth.support.TestUsers;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.UnauthorizedException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticateUserUseCaseTest {

    private AuthenticateUserUseCase useCase;

    @BeforeEach
    void setUp() {
        InMemoryUserRepository repository = new InMemoryUserRepository();
        repository.save(TestUsers.existing("medico@mail.com", UserRole.MEDICO));
        useCase = new AuthenticateUserUseCase(repository, new FakePasswordHasher(), new FakeTokenIssuer());
    }

    @Test
    void shouldReturnTokenForValidCredentials() {
        AuthResult result = useCase.execute(new LoginCommand("MEDICO@mail.com", "Senha@123"));

        assertThat(result.accessToken()).isEqualTo("token-for-medico@mail.com");
        assertThat(result.tokenType()).isEqualTo("Bearer");
        assertThat(result.role()).isEqualTo(UserRole.MEDICO);
    }

    @Test
    void shouldRejectWrongPassword() {
        assertThatThrownBy(() -> useCase.execute(new LoginCommand("medico@mail.com", "errada")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void shouldRejectUnknownOrMalformedEmailWithSameMessage() {
        assertThatThrownBy(() -> useCase.execute(new LoginCommand("naoexiste@mail.com", "Senha@123")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
        assertThatThrownBy(() -> useCase.execute(new LoginCommand("email-invalido", "Senha@123")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }
}
