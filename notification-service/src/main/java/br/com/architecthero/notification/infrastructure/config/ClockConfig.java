package br.com.architecthero.notification.infrastructure.config;

import br.com.architecthero.commons.application.ClockProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    @Bean
    public ClockProvider clockProvider() {
        return ClockProvider.systemDefault();
    }
}
