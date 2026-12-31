package br.com.architecthero.notification.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class ControllableSenderConfig {

    @Bean
    @Primary
    public ControllableSender controllableSender() {
        return new ControllableSender();
    }
}
