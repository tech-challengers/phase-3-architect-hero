package br.com.architecthero.scheduling.infrastructure.security;

import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.JwtClaims;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Valida tokens JWT emitidos pelo {@code auth-service} sem acoplar a aplicação à geração de tokens.
 */
@Component
@Profile("!local & !no-security")
public class JwtTokenValidator {

    private final JwtParser jwtParser;

    public JwtTokenValidator(JwtProperties properties) {
        String secret = properties.getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "scheduling.security.jwt.secret must be configured with at least 32 bytes"
            );
        }
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        var parserBuilder = Jwts.parser().verifyWith(key);
        if (properties.getExpectedIssuer() != null && !properties.getExpectedIssuer().isBlank()) {
            parserBuilder.requireIssuer(properties.getExpectedIssuer());
        }
        this.jwtParser = parserBuilder.build();
    }

    public AuthenticatedUser parseAndValidate(String token) {
        Claims claims = jwtParser.parseSignedClaims(token).getPayload();

        String tokenType = claims.get(JwtClaims.TOKEN_TYPE, String.class);
        if (tokenType != null && !JwtClaims.ACCESS_TOKEN.equalsIgnoreCase(tokenType)) {
            throw new JwtException("Only ACCESS tokens are accepted for API access");
        }

        String rawUserId = claims.get(JwtClaims.USER_ID, String.class);
        if (rawUserId == null || rawUserId.isBlank()) {
            rawUserId = claims.getSubject();
        }
        UUID userId = parseUuid(rawUserId);

        String name = claims.get(JwtClaims.NAME, String.class);
        String email = claims.get(JwtClaims.EMAIL, String.class);
        if ((email == null || email.isBlank()) && claims.getSubject() != null && claims.getSubject().contains("@")) {
            email = claims.getSubject();
        }
        String rawRole = claims.get(JwtClaims.ROLE, String.class);

        try {
            UserRole role = UserRole.fromAuthority(rawRole);
            return new AuthenticatedUser(userId, name, email, role);
        } catch (ValidationException ex) {
            throw new JwtException("Invalid JWT user claims: " + ex.getMessage(), ex);
        }
    }

    private UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new JwtException("Missing user identifier claim (uid/sub)");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid UUID in user identifier claim", ex);
        }
    }
}
