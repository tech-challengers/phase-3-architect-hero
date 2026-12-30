package br.com.architecthero.notification.infrastructure.config;

import br.com.architecthero.commons.application.ClockProvider;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(NotificationProperties.class)
    static class TestConfig {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(TestConfig.class);

    @Test
    void failsToStartWithoutTokenSecretOutsideLocalProfile() {
        runner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void startsWithLocalProfileDefaults() {
        runner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).hasNotFailed();
            NotificationProperties props = context.getBean(NotificationProperties.class);
            assertThat(props.tokenSecret()).isNotBlank();
            assertThat(props.publicBaseUrl()).isEqualTo("http://localhost:8084");
            assertThat(props.scheduling().baseUrl()).isEqualTo("http://localhost:8082");
            assertThat(props.scheduling().callbackSecret()).isNotBlank();
        });
    }

    @Test
    void readsSecretsFromEnvironmentStyleProperties() {
        runner.withPropertyValues(
                "NOTIFICATION_TOKEN_SECRET=s3cret",
                "APP_PUBLIC_BASE_URL=https://example.test",
                "SCHEDULING_BASE_URL=http://scheduling:8082",
                "NOTIFICATION_CALLBACK_SECRET=cb"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(NotificationProperties.class).tokenSecret()).isEqualTo("s3cret");
        });
    }

    @Test
    void clockUsesSaoPauloZone() {
        ClockProvider clock = new ClockConfig().clockProvider();
        assertThat(clock.zoneId()).isEqualTo(ZoneId.of("America/Sao_Paulo"));
    }
}
