package br.com.architecthero.notification.infrastructure.job;

import br.com.architecthero.notification.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/** Com {@code notification.jobs.enabled=false} (padrão dos testes), o job não é registrado. */
class ReminderJobDisabledTest extends AbstractIntegrationTest {

    @Autowired ApplicationContext context;

    @Test
    void jobIsNotRegisteredWhenDisabled() {
        assertThat(context.getBeansOfType(ReminderJob.class)).isEmpty();
    }
}
