package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.RegisterUserCommand;
import br.com.architecthero.auth.application.dto.UserResult;
import br.com.architecthero.auth.domain.exception.EmailAlreadyRegisteredException;
import br.com.architecthero.auth.support.InMemoryUserRepository;
import br.com.architecthero.auth.support.TestDoubles.DirectTransactionRunner;
import br.com.architecthero.auth.support.TestDoubles.FakePasswordHasher;
import br.com.architecthero.auth.support.TestDoubles.FakeSecurityContext;
import br.com.architecthero.auth.support.TestDoubles.RecordingEventPublisher;
import br.com.architecthero.auth.support.TestUsers;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.messaging.event.EventTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static br.com.architecthero.auth.support.TestDoubles.fixedClock;
import static br.com.architecthero.auth.support.TestUsers.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegisterUserUseCaseTest {

    private InMemoryUserRepository repository;
    private RecordingEventPublisher publisher;
    private FakeSecurityContext securityContext;
    private RegisterUserUseCase useCase;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
        publisher = new RecordingEventPublisher();
        securityContext = new FakeSecurityContext();
        useCase = new RegisterUserUseCase(repository, new FakePasswordHasher(), publisher, securityContext,
                new DirectTransactionRunner(), fixedClock(NOW));
    }

    @Test
    void anonymousUserCanSelfRegisterAsPatient() {
        UserResult result = useCase.execute(command("paciente@mail.com", UserRole.PACIENTE));

        assertThat(result.role()).isEqualTo(UserRole.PACIENTE);
        assertThat(repository.findByEmail(new Email("paciente@mail.com"))).isPresent();
        assertThat(repository.findByEmail(new Email("paciente@mail.com")).get().getPasswordHash().value())
                .isEqualTo("hashed:Senha@123");
        assertThat(publisher.events).singleElement()
                .satisfies(event -> assertThat(event.eventType()).isEqualTo(EventTypes.USER_CREATED));
    }

    @Test
    void anonymousUserCannotRegisterDoctor() {
        assertThatThrownBy(() -> useCase.execute(command("medico@mail.com", UserRole.MEDICO)))
                .isInstanceOf(ForbiddenException.class);
        assertThat(repository.findAll()).isEmpty();
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void nurseCannotRegisterDoctor() {
        securityContext.loginAs(TestUsers.principalOf(TestUsers.existing("enf@mail.com", UserRole.ENFERMEIRA)));

        assertThatThrownBy(() -> useCase.execute(command("medico@mail.com", UserRole.MEDICO)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void doctorCanRegisterNurse() {
        securityContext.loginAs(TestUsers.principalOf(TestUsers.existing("med@mail.com", UserRole.MEDICO)));

        UserResult result = useCase.execute(command("enf@mail.com", UserRole.ENFERMEIRA));

        assertThat(result.role()).isEqualTo(UserRole.ENFERMEIRA);
    }

    @Test
    void shouldRejectDuplicatedEmail() {
        repository.save(TestUsers.existing("paciente@mail.com", UserRole.PACIENTE));

        assertThatThrownBy(() -> useCase.execute(command("PACIENTE@mail.com", UserRole.PACIENTE)))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void shouldRejectShortPassword() {
        RegisterUserCommand command = new RegisterUserCommand("Ana", "ana@mail.com", "123", UserRole.PACIENTE,
                LocalDate.of(1990, 1, 1), MaritalStatus.SOLTEIRO, "11988887777");

        assertThatThrownBy(() -> useCase.execute(command)).isInstanceOf(ValidationException.class);
    }

    private static RegisterUserCommand command(String email, UserRole role) {
        return new RegisterUserCommand("Usuario Teste", email, "Senha@123", role,
                LocalDate.of(1990, 1, 1), MaritalStatus.SOLTEIRO, "11988887777");
    }
}
