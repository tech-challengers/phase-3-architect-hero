package br.com.architecthero.notification.infrastructure.web;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A página e os dois POST, com PostgreSQL real: CA03, CA06, CA07, CA08 e CA17. */
@AutoConfigureMockMvc
class NotificationControllerTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired SchedulingResponseRepositoryPort schedulingResponses;
    @Autowired ResponseTokenPort tokens;

    private Notification newNotification(Duration startsIn, String patientName) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(startsIn), AppointmentStatus.AGENDADO,
                new AppointmentDetails(patientName, "paciente@example.test", patientName, "Dra. Ana Souza",
                        "Unidade Centro", "Rua das Flores, 100", "unidade@example.test"),
                now, "corr", now));
    }

    private Notification futureNotification() {
        return newNotification(Duration.ofDays(3), "Maria Paciente");
    }

    private String url(Notification n, String suffix) {
        return "/api/v1/notifications/" + n.getId() + suffix;
    }

    private String token(Notification n) {
        return tokens.generate(n.getId());
    }

    @Test
    void ca03_getShowsThePageWithTheDataAndButtonsAndChangesNothing() throws Exception {
        Notification n = futureNotification();

        mvc.perform(get(url(n, "")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(header().string("Content-Type", containsString("charset=UTF-8")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(content().string(containsString("Maria Paciente")))
                .andExpect(content().string(containsString("Dra. Ana Souza")))
                .andExpect(content().string(containsString("Unidade Centro")))
                .andExpect(content().string(containsString("data-action=\"confirm\"")))
                .andExpect(content().string(containsString("data-action=\"abort\"")));

        Notification after = notifications.findById(n.getId()).orElseThrow();
        assertThat(after.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        assertThat(after.getVersion()).isEqualTo(n.getVersion());
        assertThat(schedulingResponses.findByNotificationId(n.getId())).isEmpty();
    }

    @Test
    void getEscapesPatientDataInThePage() throws Exception {
        Notification n = newNotification(Duration.ofDays(3), "<script>alert(1)</script>");

        mvc.perform(get(url(n, "")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")));
    }

    @Test
    void getWithAnInvalidTokenOrUnknownIdIsNotFound() throws Exception {
        Notification n = futureNotification();

        mvc.perform(get(url(n, "")).param("token", "errado"))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(not(containsString("Maria Paciente"))));
        UUID unknown = UUID.randomUUID();
        mvc.perform(get("/api/v1/notifications/" + unknown).param("token", tokens.generate(unknown)))
                .andExpect(status().isNotFound());
        mvc.perform(get(url(n, ""))).andExpect(status().isNotFound());
    }

    @Test
    void getOfACancelledAppointmentIsRefusedWithAMessageAndNoButtons() throws Exception {
        Notification n = futureNotification();
        n.cancelByScheduling(Instant.now().plusSeconds(1), "corr", Instant.now());
        notifications.save(n);

        mvc.perform(get(url(n, "")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("consulta foi cancelada")))
                .andExpect(content().string(not(containsString("data-action=\"confirm\""))));
    }

    @Test
    void getOfAStartedAppointmentIsRefused() throws Exception {
        Notification n = newNotification(Duration.ofSeconds(-5), "Maria Paciente");

        mvc.perform(get(url(n, "")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("já começou")));
    }

    @Test
    void ca04_confirmChangesTheStatusAndCreatesTheResponseForTheScheduling() throws Exception {
        Notification n = futureNotification();

        mvc.perform(post(url(n, "/confirm")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.confirmationStatus").value("CONFIRMADA"))
                .andExpect(jsonPath("$.notificationId").value(n.getId().toString()))
                .andExpect(jsonPath("$.appointmentId").value(n.getAppointmentId().toString()));

        assertThat(notifications.findById(n.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(schedulingResponses.findByNotificationId(n.getId())).isPresent()
                .get().satisfies(r -> assertThat(r.getResponse()).isEqualTo(AppointmentStatus.CONFIRMADO));
    }

    @Test
    void ca05_abortCreatesACancellationResponse() throws Exception {
        Notification n = futureNotification();

        mvc.perform(post(url(n, "/abort")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationStatus").value("ABORTADA"));

        assertThat(schedulingResponses.findByNotificationId(n.getId())).isPresent()
                .get().satisfies(r -> assertThat(r.getResponse()).isEqualTo(AppointmentStatus.CANCELADO));
    }

    @Test
    void ca06_confirmingTwiceShowsSuccessAndDoesNotInformTheSchedulingAgain() throws Exception {
        Notification n = futureNotification();
        mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andExpect(status().isOk());
        UUID firstResponseId = schedulingResponses.findByNotificationId(n.getId()).orElseThrow().getId();

        mvc.perform(post(url(n, "/confirm")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationStatus").value("CONFIRMADA"));

        assertThat(schedulingResponses.findByNotificationId(n.getId()).orElseThrow().getId())
                .isEqualTo(firstResponseId);
    }

    @Test
    void ca07_confirmingAnAbortedNotificationIsRefused() throws Exception {
        Notification n = futureNotification();
        mvc.perform(post(url(n, "/abort")).param("token", token(n))).andExpect(status().isOk());

        mvc.perform(post(url(n, "/confirm")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ALREADY_ABORTED"))
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertThat(notifications.findById(n.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.ABORTADA);
    }

    @Test
    void ca17_abortingAConfirmedNotificationIsRefusedWithTheUnitContact() throws Exception {
        Notification n = futureNotification();
        mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andExpect(status().isOk());

        mvc.perform(post(url(n, "/abort")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_ALREADY_CONFIRMED"))
                .andExpect(jsonPath("$.unitContactEmail").value("unidade@example.test"));
        assertThat(notifications.findById(n.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.CONFIRMADA);

        mvc.perform(get(url(n, "")).param("token", token(n)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("unidade@example.test")))
                .andExpect(content().string(not(containsString("data-action=\"confirm\""))));
    }

    @Test
    void ca08_postsOnACancelledNotificationAreRefused() throws Exception {
        Notification n = futureNotification();
        n.cancelByScheduling(Instant.now().plusSeconds(1), "corr", Instant.now());
        notifications.save(n);

        mvc.perform(post(url(n, "/confirm")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPOINTMENT_CANCELLED"));
        mvc.perform(post(url(n, "/abort")).param("token", token(n)))
                .andExpect(status().isConflict());
        assertThat(schedulingResponses.findByNotificationId(n.getId())).isEmpty();
    }

    @Test
    void postOnAStartedAppointmentIsRefused() throws Exception {
        Notification n = newNotification(Duration.ofSeconds(-5), "Maria Paciente");

        mvc.perform(post(url(n, "/confirm")).param("token", token(n)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APPOINTMENT_STARTED"));
        assertThat(schedulingResponses.findByNotificationId(n.getId())).isEmpty();
    }

    @Test
    void postWithAnInvalidTokenIsNotFoundAndChangesNothing() throws Exception {
        Notification n = futureNotification();

        mvc.perform(post(url(n, "/confirm")).param("token", "errado"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INVALID_LINK"));
        assertThat(notifications.findById(n.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.PENDENTE);
    }

    @Test
    void simultaneousClicksOfTheSameResponseBothSucceedWithASingleResponseForTheScheduling() throws Exception {
        Notification n = futureNotification();
        List<Integer> statuses = runConcurrently(
                () -> mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andReturn(),
                () -> mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andReturn(),
                () -> mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andReturn());

        assertThat(statuses).containsOnly(200);
        assertThat(schedulingResponses.findByNotificationId(n.getId())).isPresent();
        assertThat(notifications.findById(n.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.CONFIRMADA);
    }

    @Test
    void simultaneousConfirmAndAbortLeaveExactlyOneWinner() throws Exception {
        Notification n = futureNotification();
        List<Integer> statuses = runConcurrently(
                () -> mvc.perform(post(url(n, "/confirm")).param("token", token(n))).andReturn(),
                () -> mvc.perform(post(url(n, "/abort")).param("token", token(n))).andReturn());

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        ConfirmationStatus winner = notifications.findById(n.getId()).orElseThrow().getConfirmationStatus();
        assertThat(winner).isIn(ConfirmationStatus.CONFIRMADA, ConfirmationStatus.ABORTADA);
        AppointmentStatus expected = winner == ConfirmationStatus.CONFIRMADA
                ? AppointmentStatus.CONFIRMADO : AppointmentStatus.CANCELADO;
        assertThat(schedulingResponses.findByNotificationId(n.getId()).orElseThrow().getResponse())
                .isEqualTo(expected);
    }

    @SafeVarargs
    private static List<Integer> runConcurrently(Callable... calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable call : calls) {
            futures.add(pool.submit(() -> {
                start.await();
                return call.call().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        pool.shutdown();
        return statuses;
    }

    @FunctionalInterface
    private interface Callable {
        MvcResult call() throws Exception;
    }
}
