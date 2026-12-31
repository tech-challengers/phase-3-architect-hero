package br.com.architecthero.notification.infrastructure.job;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.infrastructure.client.SimulatedSchedulingGateway;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** O job agendado entrega as respostas sozinho. */
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "notification.jobs.enabled=true",
        "notification.reminders.initial-delay=PT1H",
        "notification.scheduling.initial-delay=PT0S",
        "notification.scheduling.poll-interval=PT1S"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ResponseDeliveryJobTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ApplicationContext context;
    @Autowired SchedulingGatewayPort gateway;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired SchedulingResponseRepositoryPort responses;
    @Autowired ResponseTokenPort tokens;

    @Test
    void scheduledJobDeliversThePatientResponseWithoutBeingCalled() throws Exception {
        assertThat(context.getBeansOfType(ResponseDeliveryJob.class)).hasSize(1);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(Duration.ofDays(3)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr", now));
        mvc.perform(post("/api/v1/notifications/" + n.getId() + "/confirm").param("token", tokens.generate(n.getId())))
                .andExpect(status().isOk());

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(responses.findByNotificationId(n.getId()).orElseThrow().getStatus())
                        .isEqualTo(ResponseDeliveryStatus.ENTREGUE));
        assertThat(((SimulatedSchedulingGateway) gateway).calls())
                .contains(new SimulatedSchedulingGateway.Call(n.getAppointmentId(), AppointmentStatus.CONFIRMADO));
    }
}
