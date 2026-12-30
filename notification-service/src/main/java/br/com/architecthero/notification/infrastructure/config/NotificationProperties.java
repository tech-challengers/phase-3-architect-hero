package br.com.architecthero.notification.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Propriedades do serviço. Segredos e endereços não têm valor padrão fora do perfil {@code local}:
 * se faltarem, a aplicação falha na inicialização.
 */
@Validated
@ConfigurationProperties(prefix = "notification")
public record NotificationProperties(
        @NotBlank String mailFrom,
        @NotBlank String publicBaseUrl,
        @NotBlank String tokenSecret,
        @Valid @org.springframework.boot.context.properties.NestedConfigurationProperty Scheduling scheduling
) {

    public record Scheduling(
            @NotBlank String baseUrl,
            @NotBlank String callbackSecret
    ) {
    }
}
