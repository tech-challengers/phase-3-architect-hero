package br.com.architecthero.commons.security;

import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.domain.exception.UnauthorizedException;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityContractsTest {

    @Test
    void shouldResolveUserRoleFromAuthorityOrEnumName() {
        assertThat(UserRole.fromAuthority("ROLE_MEDICO")).isEqualTo(UserRole.MEDICO);
        assertThat(UserRole.fromAuthority("enfermeira")).isEqualTo(UserRole.ENFERMEIRA);
        assertThat(UserRole.fromAuthority("PACIENTE")).isEqualTo(UserRole.PACIENTE);
    }

    @Test
    void shouldEnforceRbacOnAuthenticatedUser() {
        AuthenticatedUser doctor = new AuthenticatedUser(
                UUID.randomUUID(),
                "Dr. House",
                "house@hospital.com",
                UserRole.MEDICO
        );

        assertThat(doctor.isDoctor()).isTrue();
        assertThatCode(() -> doctor.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA))
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> doctor.requireAnyRole(UserRole.PACIENTE))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void shouldThrowUnauthorizedWhenSecurityContextIsEmpty() {
        SecurityContextPort emptyPort = Optional::empty;
        assertThatThrownBy(emptyPort::requireCurrentUser)
                .isInstanceOf(UnauthorizedException.class);
    }
}
