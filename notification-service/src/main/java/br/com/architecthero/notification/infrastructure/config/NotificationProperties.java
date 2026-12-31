package br.com.architecthero.notification.infrastructure.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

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
        @Valid Scheduling scheduling,
        @Valid @NotNull Retry retry
) {

    /**
     * @param mode {@code REAL} chama o Scheduling; {@code SIMULATED} aceita tudo e só serve a testes e ao perfil
     *             {@code local}
     */
    public record Scheduling(
            @NotBlank String baseUrl,
            @NotBlank String callbackSecret,
            @NotNull Mode mode
    ) {
        public enum Mode { REAL, SIMULATED }
    }

    /** Política de retry dos e-mails: tentativas totais, primeira espera, multiplicador e espera máxima. */
    public record Retry(
            @Min(1) int maxAttempts,
            @NotNull Duration initialDelay,
            @DecimalMin("1.0") double multiplier,
            @NotNull Duration maxDelay
    ) {
    }
}
