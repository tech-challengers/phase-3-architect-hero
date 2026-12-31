package br.com.architecthero.notification.infrastructure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Liga os jobs agendados. Desligável por {@code notification.jobs.enabled=false}, como nos testes. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "notification.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
