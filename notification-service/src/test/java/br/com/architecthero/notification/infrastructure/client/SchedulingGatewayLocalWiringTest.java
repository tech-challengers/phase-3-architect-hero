package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** O perfil {@code local}, usado por padrão nos testes, simula o Scheduling. */
class SchedulingGatewayLocalWiringTest extends AbstractIntegrationTest {

    @Autowired SchedulingGatewayPort gateway;

    @Test
    void localProfileUsesTheSimulatedScheduling() {
        assertThat(gateway).isInstanceOf(SimulatedSchedulingGateway.class);
    }
}
