package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.UpdateUserCommand;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.support.InMemoryUserRepository;
import br.com.architecthero.auth.support.TestDoubles.DirectTransactionRunner;
import br.com.architecthero.auth.support.TestDoubles.FakeSecurityContext;
import br.com.architecthero.auth.support.TestDoubles.RecordingEventPublisher;
import br.com.architecthero.auth.support.TestUsers;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.UnauthorizedException;
import br.com.architecthero.commons.messaging.event.EventTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static br.com.architecthero.auth.support.TestDoubles.fixedClock;
import static br.com.architecthero.auth.support.TestUsers.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Matriz de permissões (RBAC) dos casos de uso de consulta, atualização e exclusão.
 */
class UserAccessRulesTest {

    private InMemoryUserRepository repository;
    private RecordingEventPublisher publisher;
    private FakeSecurityContext securityContext;

    private User doctor;
    private User nurse;
    private User patient;
    private User otherPatient;

    @BeforeEach
    void setUp() {
        repository = new InMemoryUserRepository();
        publisher = new RecordingEventPublisher();
        securityContext = new FakeSecurityContext();

        doctor = repository.save(TestUsers.existing("medico@mail.com", UserRole.MEDICO));
        nurse = repository.save(TestUsers.existing("enfermeira@mail.com", UserRole.ENFERMEIRA));
        patient = repository.save(TestUsers.existing("paciente@mail.com", UserRole.PACIENTE));
        otherPatient = repository.save(TestUsers.existing("outro@mail.com", UserRole.PACIENTE));
    }

    // ---------- consulta ----------

    @Test
    void patientCanReadOnlyOwnData() {
        GetUserByIdUseCase useCase = new GetUserByIdUseCase(repository, securityContext);
        securityContext.loginAs(TestUsers.principalOf(patient));

        assertThat(useCase.execute(patient.getId().value()).email()).isEqualTo("paciente@mail.com");
        assertThatThrownBy(() -> useCase.execute(otherPatient.getId().value()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void anonymousCannotReadUsers() {
        GetUserByIdUseCase useCase = new GetUserByIdUseCase(repository, securityContext);

        assertThatThrownBy(() -> useCase.execute(patient.getId().value()))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void onlyDoctorAndNurseCanListUsers() {
        ListUsersUseCase useCase = new ListUsersUseCase(repository, securityContext);

        securityContext.loginAs(TestUsers.principalOf(nurse));
        assertThat(useCase.execute()).hasSize(4);

        securityContext.loginAs(TestUsers.principalOf(patient));
        assertThatThrownBy(useCase::execute).isInstanceOf(ForbiddenException.class);
    }

    // ---------- atualização ----------

    @Test
    void patientCanUpdateOwnDataButNotRole() {
        UpdateUserUseCase useCase = updateUseCase();
        securityContext.loginAs(TestUsers.principalOf(patient));

        useCase.execute(update(patient, "Paciente Novo Nome", UserRole.PACIENTE));
        assertThat(repository.findById(patient.getId()).orElseThrow().getName().value())
                .isEqualTo("Paciente Novo Nome");
        assertThat(publisher.events).singleElement()
                .satisfies(event -> assertThat(event.eventType()).isEqualTo(EventTypes.USER_UPDATED));

        assertThatThrownBy(() -> useCase.execute(update(patient, "Paciente", UserRole.MEDICO)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void patientCannotUpdateAnotherPatient() {
        UpdateUserUseCase useCase = updateUseCase();
        securityContext.loginAs(TestUsers.principalOf(patient));

        assertThatThrownBy(() -> useCase.execute(update(otherPatient, "Hacker", UserRole.PACIENTE)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void nurseCanUpdatePatientButNotDoctor() {
        UpdateUserUseCase useCase = updateUseCase();
        securityContext.loginAs(TestUsers.principalOf(nurse));

        useCase.execute(update(patient, "Paciente Atualizado", UserRole.PACIENTE));

        assertThatThrownBy(() -> useCase.execute(update(doctor, "Medico", UserRole.MEDICO)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void doctorCanChangeRole() {
        UpdateUserUseCase useCase = updateUseCase();
        securityContext.loginAs(TestUsers.principalOf(doctor));

        useCase.execute(update(nurse, "Enfermeira Promovida", UserRole.MEDICO));

        assertThat(repository.findById(nurse.getId()).orElseThrow().getRole()).isEqualTo(UserRole.MEDICO);
    }

    // ---------- exclusão ----------

    @Test
    void onlyDoctorCanDeleteAndNotHimself() {
        DeleteUserUseCase useCase = new DeleteUserUseCase(repository, publisher, securityContext,
                new DirectTransactionRunner(), fixedClock(NOW));

        securityContext.loginAs(TestUsers.principalOf(nurse));
        assertThatThrownBy(() -> useCase.execute(patient.getId().value()))
                .isInstanceOf(ForbiddenException.class);

        securityContext.loginAs(TestUsers.principalOf(doctor));
        assertThatThrownBy(() -> useCase.execute(doctor.getId().value()))
                .isInstanceOf(BusinessRuleException.class);

        useCase.execute(patient.getId().value());
        assertThat(repository.findById(patient.getId())).isEmpty();
        assertThat(publisher.events).singleElement()
                .satisfies(event -> assertThat(event.eventType()).isEqualTo(EventTypes.USER_DELETED));
    }

    private UpdateUserUseCase updateUseCase() {
        return new UpdateUserUseCase(repository, publisher, securityContext,
                new DirectTransactionRunner(), fixedClock(NOW));
    }

    private static UpdateUserCommand update(User target, String newName, UserRole role) {
        return new UpdateUserCommand(target.getId().value(), newName, target.getEmail().value(), role,
                LocalDate.of(1990, 5, 20), MaritalStatus.CASADO, "11988887777");
    }
}
