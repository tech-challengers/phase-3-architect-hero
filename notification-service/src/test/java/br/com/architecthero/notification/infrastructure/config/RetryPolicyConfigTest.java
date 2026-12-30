package br.com.architecthero.notification.infrastructure.config;

import br.com.architecthero.commons.messaging.RetryPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class RetryPolicyConfigTest {

    @Configuration
    @EnableConfigurationProperties(NotificationProperties.class)
    static class TestConfig {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfig.class)
            .withPropertyValues("spring.profiles.active=local");

    private static List<Duration> waits(RetryPolicy policy) {
        // Espera antes da tentativa seguinte, depois de falhar a tentativa k (1 é o processamento original).
        return IntStream.rangeClosed(1, policy.maxAttempts())
                .filter(policy::shouldRetry)
                .mapToObj(policy::delayForAttempt)
                .toList();
    }

    @Test
    void defaultPolicyHasSevenWaits() {
        runner.run(context -> {
            RetryPolicy policy = new RetryConfig().retryPolicy(context.getBean(NotificationProperties.class));

            assertThat(policy.maxAttempts()).isEqualTo(8);
            assertThat(waits(policy)).containsExactly(
                    Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(2), Duration.ofMinutes(4),
                    Duration.ofMinutes(5), Duration.ofMinutes(5), Duration.ofMinutes(5));
            assertThat(policy.shouldRetry(7)).isTrue();
            assertThat(policy.shouldRetry(8)).isFalse();
        });
    }

    @Test
    void policyValuesComeFromProperties() {
        runner.withPropertyValues(
                "notification.retry.max-attempts=4",
                "notification.retry.initial-delay=2s",
                "notification.retry.multiplier=3.0",
                "notification.retry.max-delay=10s"
        ).run(context -> {
            RetryPolicy policy = new RetryConfig().retryPolicy(context.getBean(NotificationProperties.class));

            assertThat(waits(policy)).containsExactly(Duration.ofSeconds(2), Duration.ofSeconds(6), Duration.ofSeconds(10));
        });
    }

    @Test
    void invalidRetrySettingsPreventStartup() {
        runner.withPropertyValues("notification.retry.max-attempts=0").run(context -> assertThat(context).hasFailed());
    }
}
