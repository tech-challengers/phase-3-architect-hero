package br.com.architecthero.auth.domain.model;

import br.com.architecthero.auth.domain.event.UserChangedEvent;
import br.com.architecthero.auth.support.TestUsers;
import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.messaging.event.EventTypes;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static br.com.architecthero.auth.support.TestUsers.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserTest {

    @Test
    void registerShouldEmitUserCreatedEvent() {
        User user = User.register(new FullName("Ana Souza"), new Email("ANA@Mail.com"),
                new PasswordHash("hash"), UserRole.PACIENTE, LocalDate.of(1995, 3, 10),
                MaritalStatus.CASADO, new PhoneNumber("(11) 98888-7777"), NOW);

        List<DomainEvent> events = user.pullDomainEvents();

        assertThat(events).hasSize(1);
        UserChangedEvent event = (UserChangedEvent) events.getFirst();
        assertThat(event.eventType()).isEqualTo(EventTypes.USER_CREATED);
        assertThat(event.operation()).isEqualTo(EventOperation.CREATED);
        assertThat(event.aggregateType()).isEqualTo(AggregateType.USER);
        assertThat(event.aggregateId()).isEqualTo(user.getId().value().toString());
        assertThat(event.email()).isEqualTo("ana@mail.com");
        assertThat(event.phone()).isEqualTo("11988887777");
        assertThat(user.getDomainEvents()).isEmpty();
    }

    @Test
    void updateShouldChangeDataAndEmitUserUpdatedEvent() {
        User user = TestUsers.existing("joao@mail.com", UserRole.PACIENTE);

        user.update(new FullName("Joao Silva"), new Email("joao.silva@mail.com"), UserRole.PACIENTE,
                LocalDate.of(1990, 1, 1), MaritalStatus.CASADO, new PhoneNumber("11977776666"),
                NOW.plusSeconds(60));

        assertThat(user.getEmail().value()).isEqualTo("joao.silva@mail.com");
        assertThat(user.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(user.pullDomainEvents())
                .singleElement()
                .extracting(DomainEvent::eventType)
                .isEqualTo(EventTypes.USER_UPDATED);
    }

    @Test
    void deleteShouldEmitUserDeletedEvent() {
        User user = TestUsers.existing("maria@mail.com", UserRole.ENFERMEIRA);

        user.delete(NOW);

        assertThat(user.pullDomainEvents())
                .singleElement()
                .extracting(DomainEvent::eventType)
                .isEqualTo(EventTypes.USER_DELETED);
    }

    @Test
    void shouldRejectBirthDateInTheFuture() {
        assertThatThrownBy(() -> User.register(new FullName("Bebe Futuro"), new Email("futuro@mail.com"),
                new PasswordHash("hash"), UserRole.PACIENTE, LocalDate.of(2030, 1, 1),
                MaritalStatus.SOLTEIRO, new PhoneNumber("11988887777"), NOW))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("future");
    }

    @Test
    void passwordHashShouldNotLeakInToString() {
        assertThat(new PasswordHash("$2a$10$secret").toString()).doesNotContain("secret");
    }
}
