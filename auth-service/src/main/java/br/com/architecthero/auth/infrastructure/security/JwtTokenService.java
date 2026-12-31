package br.com.architecthero.auth.infrastructure.security;

import br.com.architecthero.auth.application.port.TokenIssuer;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.JwtClaims;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Emite e valida tokens JWT (HMAC-SHA) usando as claims padronizadas em {@link JwtClaims}.
 */
@Component
public class JwtTokenService implements TokenIssuer {

    private final JwtProperties properties;
    private final SecretKey key;
    private final ClockProvider clock;

    public JwtTokenService(JwtProperties properties, ClockProvider clock) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.clock = clock;
    }

    @Override
    public IssuedToken issueAccessToken(User user) {
        Instant now = clock.now();
        Instant expiresAt = now.plus(properties.expiration());

        String token = Jwts.builder()
                .issuer(properties.issuer())
                .subject(user.getId().value().toString())
                .claim(JwtClaims.USER_ID, user.getId().value().toString())
                .claim(JwtClaims.NAME, user.getName().value())
                .claim(JwtClaims.EMAIL, user.getEmail().value())
                .claim(JwtClaims.ROLE, user.getRole().name())
                .claim(JwtClaims.TOKEN_TYPE, JwtClaims.ACCESS_TOKEN)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();

        return new IssuedToken(token, properties.expiration().toSeconds());
    }

    /**
     * Valida assinatura, emissor e expiração e converte as claims em {@link AuthenticatedUser}.
     *
     * @throws RuntimeException se o token for inválido ou expirado
     */
    public AuthenticatedUser parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.issuer())
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (!JwtClaims.ACCESS_TOKEN.equals(claims.get(JwtClaims.TOKEN_TYPE, String.class))) {
            throw new IllegalArgumentException("Token is not an access token");
        }

        return new AuthenticatedUser(
                UUID.fromString(claims.get(JwtClaims.USER_ID, String.class)),
                claims.get(JwtClaims.NAME, String.class),
                claims.get(JwtClaims.EMAIL, String.class),
                UserRole.fromAuthority(claims.get(JwtClaims.ROLE, String.class))
        );
    }
}
