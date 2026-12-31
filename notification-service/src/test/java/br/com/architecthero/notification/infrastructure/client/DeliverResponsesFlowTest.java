package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.application.usecase.DeliverResponsesUseCase;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.LogCapture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Da resposta do paciente à entrega ao Scheduling (simulado), com PostgreSQL real: CA04, CA05, CA16, CA18, CA20. */
@AutoConfigureMockMvc
class DeliverResponsesFlowTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired SchedulingGatewayPort gatewayPort;
    @Autowired DeliverResponsesUseCase deliverResponses;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired SchedulingResponseRepositoryPort responses;
    @Autowired ResponseTokenPort tokens;
    @Autowired JdbcTemplate jdbc;

    private SimulatedSchedulingGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = (SimulatedSchedulingGateway) gatewayPort;
        gateway.reset();
    }

    private Notification notification(Duration startsIn) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(startsIn), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A",
                        "u@example.test"),
                now, "corr", now));
    }

    private void patientResponds(Notification n, String action) throws Exception {
        mvc.perform(post("/api/v1/notifications/" + n.getId() + "/" + action).param("token", tokens.generate(n.getId())))
                .andExpect(status().isOk());
    }

    private SchedulingResponse responseOf(Notification n) {
        return responses.findByNotificationId(n.getId()).orElseThrow();
    }

    private List<SimulatedSchedulingGateway.Call> callsFor(Notification n) {
        return gateway.calls().stream().filter(c -> c.appointmentId().equals(n.getAppointmentId())).toList();
    }

    private void makeDueNow(Notification n) {
        jdbc.update("UPDATE scheduling_response SET next_attempt_at = now() - interval '1 second' WHERE notification_id = ?",
                n.getId());
    }

    @Test
    void ca04_confirmationReachesTheScheduling() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "confirm");
        assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);

        deliverResponses.execute(50);

        assertThat(callsFor(n)).containsExactly(
                new SimulatedSchedulingGateway.Call(n.getAppointmentId(), AppointmentStatus.CONFIRMADO));
        assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
        assertThat(responseOf(n).getDeliveredAt()).isNotNull();
    }

    @Test
    void ca05_abortReachesTheSchedulingAsCancellation() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "abort");

        deliverResponses.execute(50);

        assertThat(callsFor(n)).containsExactly(
                new SimulatedSchedulingGateway.Call(n.getAppointmentId(), AppointmentStatus.CANCELADO));
        assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
    }

    @Test
    void ca06_aRepeatedConfirmationDoesNotInformTheSchedulingTwice() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "confirm");
        deliverResponses.execute(50);
        patientResponds(n, "confirm");
        deliverResponses.execute(50);

        assertThat(callsFor(n)).hasSize(1);
    }

    @Test
    void ca16_patientSeesSuccessWhileTheSchedulingIsDownAndTheResponseIsDeliveredLater() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        gateway.willReturn(SchedulingCallResult.temporaryFailure("Scheduling respondeu 503."));

        patientResponds(n, "confirm"); // o paciente recebe 200 sem esperar o Scheduling

        deliverResponses.execute(50);
        SchedulingResponse afterFailure = responseOf(n);
        assertThat(afterFailure.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
        assertThat(afterFailure.getAttempts()).isEqualTo(1);
        assertThat(afterFailure.getNextAttemptAt()).isAfter(Instant.now().plusSeconds(20));

        deliverResponses.execute(50);
        assertThat(callsFor(n)).hasSize(1); // ainda não venceu a espera

        makeDueNow(n);
        deliverResponses.execute(50);
        assertThat(callsFor(n)).hasSize(2);
        assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
    }

    @Test
    void ca18_definitiveRefusalIsRecordedWithTheReasonAndNotRepeated() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "confirm");
        gateway.willReturn(SchedulingCallResult.refused("Scheduling respondeu 422: consulta cancelada ou encerrada."));

        deliverResponses.execute(50);
        makeDueNow(n);
        deliverResponses.execute(50);

        SchedulingResponse response = responseOf(n);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.RECUSADA);
        assertThat(response.getLastError()).contains("422");
        assertThat(callsFor(n)).hasSize(1);
    }

    @Test
    void ca20_responseExpiresWhenTheAppointmentStartsBeforeTheSchedulingAccepts() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "confirm");
        gateway.willReturn(SchedulingCallResult.temporaryFailure("Scheduling fora do ar"));
        deliverResponses.execute(50);

        jdbc.update("UPDATE notification SET starts_at = now() - interval '1 minute' WHERE id = ?", n.getId());
        makeDueNow(n);
        try (LogCapture logs = new LogCapture()) {
            deliverResponses.execute(50);

            assertThat(logs.errors()).anySatisfy(e -> assertThat(e.getFormattedMessage())
                    .contains("expirou").contains(n.getAppointmentId().toString()));
        }

        assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.EXPIRADA);
        assertThat(callsFor(n)).hasSize(1);
    }

    @Test
    void simultaneousInstancesDeliverEachResponseExactlyOnce() throws Exception {
        List<Notification> all = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Notification n = notification(Duration.ofDays(3));
            patientResponds(n, "confirm");
            all.add(n);
        }

        int instances = 4;
        ExecutorService pool = Executors.newFixedThreadPool(instances);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < instances; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                DeliverResponsesUseCase.Result result;
                do {
                    result = deliverResponses.execute(3);
                } while (result.processed() > 0);
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        pool.shutdown();

        for (Notification n : all) {
            assertThat(callsFor(n)).as("chamadas da consulta %s", n.getAppointmentId()).hasSize(1);
            assertThat(responseOf(n).getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
        }
    }

    @Test
    void aResponseWithAnActiveLeaseIsNotTakenByAnotherInstance() throws Exception {
        Notification n = notification(Duration.ofDays(3));
        patientResponds(n, "confirm");
        jdbc.update("UPDATE scheduling_response SET lease_until = now() + interval '1 minute' WHERE notification_id = ?",
                n.getId());

        deliverResponses.execute(50);
        assertThat(callsFor(n)).isEmpty();

        jdbc.update("UPDATE scheduling_response SET lease_until = now() - interval '1 second' WHERE notification_id = ?",
                n.getId());
        deliverResponses.execute(50);
        assertThat(callsFor(n)).hasSize(1);
    }
}
