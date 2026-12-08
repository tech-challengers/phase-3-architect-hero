package br.com.architecthero.scheduling.infrastructure.security;

import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@Profile({"local", "no-security"})
public class LocalSecurityContextAdapter implements SecurityContextPort {

    private static final AuthenticatedUser LOCAL_USER = new AuthenticatedUser(
            UUID.fromString("0193a000-0000-7000-8000-000000000005"),
            "Usuaria Local",
            "local@architecthero.dev",
            UserRole.ENFERMEIRA
    );

    @Override
    public Optional<AuthenticatedUser> currentUser() {
        return Optional.of(LOCAL_USER);
    }
}
