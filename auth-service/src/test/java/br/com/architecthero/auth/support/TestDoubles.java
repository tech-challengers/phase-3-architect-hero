package br.com.architecthero.auth.support;

import br.com.architecthero.auth.application.port.PasswordHasher;
import br.com.architecthero.auth.application.port.TokenIssuer;
import br.com.architecthero.auth.application.port.TransactionRunner;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.domain.model.DomainEvent;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Implementações simples das portas para testar os casos de uso sem Spring, banco ou Mockito.
 */
public final class TestDoubles {

    private TestDoubles() {
    }

    public static final class FakePasswordHasher implements PasswordHasher {
        @Override
        public String hash(String rawPassword) {
            return "hashed:" + rawPassword;
        }

        @Override
        public boolean matches(String rawPassword, String hashedPassword) {
            return hash(rawPassword).equals(hashedPassword);
        }
    }

    public static final class FakeTokenIssuer implements TokenIssuer {
        @Override
        public IssuedToken issueAccessToken(User user) {
            return new IssuedToken("token-for-" + user.getEmail().value(), 3600);
        }
    }

    public static final class RecordingEventPublisher implements EventPublisher {
        public final List<DomainEvent> events = new ArrayList<>();

        @Override
        public void publish(DomainEvent event) {
            events.add(event);
        }
    }

    public static final class FakeSecurityContext implements SecurityContextPort {
        private AuthenticatedUser current;

        public void loginAs(AuthenticatedUser user) {
            this.current = user;
        }

        public void logout() {
            this.current = null;
        }

        @Override
        public Optional<AuthenticatedUser> currentUser() {
            return Optional.ofNullable(current);
        }
    }

    public static final class DirectTransactionRunner implements TransactionRunner {
        @Override
        public <T> T inTransaction(Supplier<T> action) {
            return action.get();
        }
    }

    public static ClockProvider fixedClock(Instant instant) {
        return new ClockProvider() {
            @Override
            public Instant now() {
                return instant;
            }

            @Override
            public ZoneId zoneId() {
                return ZoneId.of("America/Sao_Paulo");
            }
        };
    }
}
