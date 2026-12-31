package br.com.architecthero.auth.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Configurações do JWT (prefixo {@code auth.jwt} no application.yml).
 *
 * @param secret     chave HMAC com no mínimo 32 caracteres (256 bits)
 * @param expiration tempo de validade do token de acesso
 * @param issuer     emissor gravado no token
 */
@ConfigurationProperties("auth.jwt")
public record JwtProperties(String secret, Duration expiration, String issuer) {

    public JwtProperties {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("auth.jwt.secret must have at least 32 characters");
        }
        expiration = expiration == null ? Duration.ofHours(1) : expiration;
        issuer = issuer == null || issuer.isBlank() ? "architect-hero-auth" : issuer;
    }
}
