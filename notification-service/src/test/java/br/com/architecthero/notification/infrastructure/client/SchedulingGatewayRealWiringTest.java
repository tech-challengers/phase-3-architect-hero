package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

/** Com {@code notification.scheduling.mode=REAL} (o padrão fora do perfil local), o cliente é o REST. */
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "notification.jobs.enabled=false",
        "notification.scheduling.mode=REAL"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SchedulingGatewayRealWiringTest extends AbstractIntegrationTest {

    @Autowired SchedulingGatewayPort gateway;

    @Test
    void realModeUsesTheRestClient() {
        assertThat(gateway).isInstanceOf(RestSchedulingGateway.class);
    }
}
