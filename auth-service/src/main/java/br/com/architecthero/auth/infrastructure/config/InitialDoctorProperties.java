package br.com.architecthero.auth.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dados do primeiro MEDICO criado na subida da aplicação (prefixo {@code auth.bootstrap}).
 * Use apenas em ambiente local/acadêmico; em produção, desligue com {@code enabled: false}.
 */
@ConfigurationProperties("auth.bootstrap")
public record InitialDoctorProperties(
        boolean enabled,
        String name,
        String email,
        String password,
        String phone
) {
}
