package br.com.architecthero.scheduling.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriedades de validação de tokens JWT emitidos pelo {@code auth-service}.
 *
 * <p>TODO [auth-service - @Nico]:
 * Alinhar a chave secreta (ou migrar para chave pública RSA/JWKS) com o {@code auth-service}
 * e o API Gateway no ambiente integrado.
 */
@ConfigurationProperties(prefix = "scheduling.security.jwt")
public class JwtProperties {

    private String secret;
    private String expectedIssuer;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getExpectedIssuer() {
        return expectedIssuer;
    }

    public void setExpectedIssuer(String expectedIssuer) {
        this.expectedIssuer = expectedIssuer;
    }
}
