package br.com.architecthero.scheduling.infrastructure.security;

import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.JwtClaims;
import br.com.architecthero.scheduling.TestFixtures;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenValidatorTest {

    private JwtTokenValidator validator;

    @BeforeEach
    void setUp() {
        JwtProperties props = new JwtProperties();
        props.setSecret(TestFixtures.TEST_JWT_SECRET);
        props.setExpectedIssuer(TestFixtures.TEST_ISSUER);
        validator = new JwtTokenValidator(props);
    }

    @Test
    @DisplayName("Given valid ACCESS JWT for MEDICO, ENFERMEIRA, or PACIENTE When validating Then extracts AuthenticatedUser")
    void givenValidJwtWhenValidatingThenReturnsAuthenticatedUser() {
        AuthenticatedUser doctor = TestFixtures.doctorUser();
        String token = TestFixtures.generateJwt(doctor);

        AuthenticatedUser parsed = validator.parseAndValidate(token);

        assertThat(parsed.userId()).isEqualTo(doctor.userId());
        assertThat(parsed.name()).isEqualTo(doctor.name());
        assertThat(parsed.email()).isEqualTo(doctor.email());
        assertThat(parsed.role()).isEqualTo(UserRole.MEDICO);
    }

    @Test
    @DisplayName("Given REFRESH token When validating Then rejects with JwtException")
    void givenRefreshTokenWhenValidatingThenThrowsJwtException() {
        String refreshToken = TestFixtures.generateJwt(
                TestFixtures.nurseUser(),
                JwtClaims.REFRESH_TOKEN,
                TestFixtures.TEST_ISSUER,
                TestFixtures.TEST_JWT_SECRET,
                3600
        );

        assertThatThrownBy(() -> validator.parseAndValidate(refreshToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Given expired token, wrong signature, or wrong issuer When validating Then rejects with JwtException")
    void givenExpiredOrTamperedTokenWhenValidatingThenThrowsJwtException() {
        String expired = TestFixtures.generateJwt(
                TestFixtures.doctorUser(),
                JwtClaims.ACCESS_TOKEN,
                TestFixtures.TEST_ISSUER,
                TestFixtures.TEST_JWT_SECRET,
                -60
        );
        assertThatThrownBy(() -> validator.parseAndValidate(expired)).isInstanceOf(JwtException.class);

        String wrongSecret = TestFixtures.generateJwt(
                TestFixtures.doctorUser(),
                JwtClaims.ACCESS_TOKEN,
                TestFixtures.TEST_ISSUER,
                "another-secret-key-with-at-least-32-bytes-length",
                3600
        );
        assertThatThrownBy(() -> validator.parseAndValidate(wrongSecret)).isInstanceOf(JwtException.class);

        String wrongIssuer = TestFixtures.generateJwt(
                TestFixtures.doctorUser(),
                JwtClaims.ACCESS_TOKEN,
                "wrong-issuer",
                TestFixtures.TEST_JWT_SECRET,
                3600
        );
        assertThatThrownBy(() -> validator.parseAndValidate(wrongIssuer)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Given JWT missing uid or with invalid role When validating Then rejects with JwtException")
    void givenMissingClaimsWhenValidatingThenThrowsJwtException() {
        var key = Keys.hmacShaKeyFor(TestFixtures.TEST_JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        String missingUid = Jwts.builder()
                .issuer(TestFixtures.TEST_ISSUER)
                .claim(JwtClaims.NAME, "Dr. Sem Id")
                .claim(JwtClaims.EMAIL, "semid@hospital.com")
                .claim(JwtClaims.ROLE, "MEDICO")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(key)
                .compact();
        assertThatThrownBy(() -> validator.parseAndValidate(missingUid)).isInstanceOf(JwtException.class);

        String invalidRole = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .issuer(TestFixtures.TEST_ISSUER)
                .claim(JwtClaims.NAME, "Admin")
                .claim(JwtClaims.EMAIL, "admin@hospital.com")
                .claim(JwtClaims.ROLE, "ADMIN_UNKNOWN")
                .expiration(Date.from(Instant.now().plusSeconds(600)))
                .signWith(key)
                .compact();
        assertThatThrownBy(() -> validator.parseAndValidate(invalidRole)).isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Given short JWT secret When constructing validator Then throws IllegalStateException")
    void givenShortSecretWhenConstructingThenThrowsIllegalStateException() {
        JwtProperties shortProps = new JwtProperties();
        shortProps.setSecret("too-short");
        assertThatThrownBy(() -> new JwtTokenValidator(shortProps))
                .isInstanceOf(IllegalStateException.class);
    }
}
