package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.messaging.RetryPolicy;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.support.Fakes;
import br.com.architecthero.notification.support.LogCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class DeliverResponsesUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));
    private static final RetryPolicy BACKOFF = new RetryPolicy(8, Duration.ofSeconds(30), 2.0, Duration.ofMinutes(5));

    private record Call(UUID appointmentId, AppointmentStatus status) {
    }

    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private Fakes.InMemorySchedulingResponses responses;
    private final List<Call> calls = new ArrayList<>();
    private final Queue<SchedulingCallResult> scripted = new LinkedList<>();
    private DeliverResponsesUseCase useCase;
    private Notification notification;
    private LogCapture logs;

    @BeforeEach
    void setUp() {
        logs = new LogCapture();
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        responses = new Fakes.InMemorySchedulingResponses();
        useCase = new DeliverResponsesUseCase(responses, notifications, (appointmentId, status) -> {
            calls.add(new Call(appointmentId, status));
            SchedulingCallResult next = scripted.poll();
            return next != null ? next : SchedulingCallResult.accepted();
        }, new Fakes.DirectTransactionRunner(), clock, BACKOFF);
        notification = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                NOW, "corr", NOW));
    }

    @AfterEach
    void tearDown() {
        logs.close();
    }

    private SchedulingResponse saved(AppointmentStatus response) {
        return responses.save(SchedulingResponse.create(UUID.randomUUID(), notification.getId(), response, NOW));
    }

    @Test
    void ca04_confirmationIsCommunicatedWithTheAppointmentIdAndMarkedDelivered() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);

        DeliverResponsesUseCase.Result result = useCase.execute(10);

        assertThat(calls).containsExactly(new Call(notification.getAppointmentId(), AppointmentStatus.CONFIRMADO));
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
        assertThat(response.getDeliveredAt()).isEqualTo(NOW);
        assertThat(result.delivered()).isEqualTo(1);
    }

    @Test
    void ca05_abortIsCommunicatedAsCancellation() {
        SchedulingResponse response = saved(AppointmentStatus.CANCELADO);

        useCase.execute(10);

        assertThat(calls).containsExactly(new Call(notification.getAppointmentId(), AppointmentStatus.CANCELADO));
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
    }

    @Test
    void deliveredResponseIsNeverSentAgain() {
        saved(AppointmentStatus.CONFIRMADO);
        useCase.execute(10);
        clock.set(NOW.plus(Duration.ofHours(1)));

        assertThat(useCase.execute(10).processed()).isZero();
        assertThat(calls).hasSize(1);
    }

    @Test
    void ca16_unavailableSchedulingKeepsTheResponseAndRetriesWithGrowingWaits() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.temporaryFailure("Scheduling respondeu 503."));
        scripted.add(SchedulingCallResult.temporaryFailure("Scheduling respondeu 503."));
        scripted.add(SchedulingCallResult.temporaryFailure("Scheduling respondeu 503."));

        Instant now = NOW;
        List<Duration> waits = new ArrayList<>();
        for (int attempt = 1; attempt <= 3; attempt++) {
            clock.set(now);
            assertThat(useCase.execute(10).toRetry()).isEqualTo(1);
            assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
            waits.add(Duration.between(now, response.getNextAttemptAt()));
            now = response.getNextAttemptAt();
        }
        assertThat(waits).containsExactly(Duration.ofSeconds(30), Duration.ofMinutes(1), Duration.ofMinutes(2));

        clock.set(now);
        assertThat(useCase.execute(10).delivered()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
        assertThat(calls).hasSize(4);
    }

    @Test
    void waitBetweenAttemptsStopsGrowingAtFiveMinutes() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        Instant now = NOW;
        Duration last = Duration.ZERO;
        for (int attempt = 1; attempt <= 10; attempt++) {
            scripted.add(SchedulingCallResult.temporaryFailure("sem resposta"));
            clock.set(now);
            useCase.execute(10);
            last = Duration.between(now, response.getNextAttemptAt());
            now = response.getNextAttemptAt();
        }
        assertThat(last).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void responseIsNotRetriedBeforeItsNextAttemptTime() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.temporaryFailure("sem resposta"));
        useCase.execute(10);

        clock.set(response.getNextAttemptAt().minusSeconds(1));
        assertThat(useCase.execute(10).processed()).isZero();
        assertThat(calls).hasSize(1);
    }

    @Test
    void ca18_definitiveRefusalIsRecordedWithTheReasonAndNeverRepeated() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.refused("Scheduling respondeu 422: a mudança não é mais possível."));

        DeliverResponsesUseCase.Result result = useCase.execute(10);

        assertThat(result.refused()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.RECUSADA);
        assertThat(response.getLastError()).contains("422");
        clock.set(NOW.plus(Duration.ofHours(1)));
        assertThat(useCase.execute(10).processed()).isZero();
        assertThat(calls).hasSize(1);
    }

    @Test
    void badRequestIsRefusedWithAnErrorLogBecauseItIsAFlawOfTheNotification() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.invalidRequest("Scheduling respondeu 400: corpo da chamada inválido."));

        useCase.execute(10);

        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.RECUSADA);
        assertThat(logs.errors()).singleElement().satisfies(e ->
                assertThat(e.getFormattedMessage()).contains("erro do Notification"));
    }

    @Test
    void forbiddenIsRetriedWithAnErrorLogAboutTheConfiguration() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.forbidden("Scheduling respondeu 403: segredo de serviço recusado."));

        DeliverResponsesUseCase.Result result = useCase.execute(10);

        assertThat(result.toRetry()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
        assertThat(response.getNextAttemptAt()).isAfter(NOW);
        assertThat(logs.errors()).singleElement().satisfies(e ->
                assertThat(e.getFormattedMessage()).contains("NOTIFICATION_CALLBACK_SECRET"));
    }

    @Test
    void ca20_responseIsExpiredWhenTheAppointmentStartsBeforeItIsAccepted() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        scripted.add(SchedulingCallResult.temporaryFailure("Scheduling fora do ar"));
        useCase.execute(10);

        clock.set(STARTS_AT);
        DeliverResponsesUseCase.Result result = useCase.execute(10);

        assertThat(result.expired()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.EXPIRADA);
        assertThat(calls).hasSize(1);
        assertThat(logs.errors()).singleElement().satisfies(e ->
                assertThat(e.getFormattedMessage()).contains("expirou").contains("já começou"));
        clock.set(STARTS_AT.plus(Duration.ofHours(1)));
        assertThat(useCase.execute(10).processed()).isZero();
    }

    @Test
    void ca20_oneSecondBeforeTheStartTheResponseIsStillDelivered() {
        saved(AppointmentStatus.CONFIRMADO);
        clock.set(STARTS_AT.minusSeconds(1));

        assertThat(useCase.execute(10).delivered()).isEqualTo(1);
    }

    @Test
    void anUnexpectedExceptionFromTheGatewayIsTreatedAsTemporary() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        DeliverResponsesUseCase failing = new DeliverResponsesUseCase(responses, notifications,
                (appointmentId, status) -> {
                    throw new IllegalStateException("falha com dados internos");
                }, new Fakes.DirectTransactionRunner(), clock, BACKOFF);

        DeliverResponsesUseCase.Result result = failing.execute(10);

        assertThat(result.toRetry()).isEqualTo(1);
        assertThat(response.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
        assertThat(response.getLastError()).isEqualTo("IllegalStateException");
    }

    @Test
    void responseReservedByAnotherInstanceIsLeftAloneUntilTheLeaseExpires() {
        SchedulingResponse response = saved(AppointmentStatus.CONFIRMADO);
        response.reserve(NOW, DeliverResponsesUseCase.LEASE);

        assertThat(useCase.execute(10).processed()).isZero();

        clock.set(NOW.plus(DeliverResponsesUseCase.LEASE));
        assertThat(useCase.execute(10).delivered()).isEqualTo(1);
    }

    @Test
    void respectsTheBatchSize() {
        for (int i = 0; i < 5; i++) {
            Notification other = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                    AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
            responses.save(SchedulingResponse.create(UUID.randomUUID(), other.getId(), AppointmentStatus.CONFIRMADO, NOW));
        }
        assertThat(useCase.execute(3).processed()).isEqualTo(3);
        assertThat(useCase.execute(3).processed()).isEqualTo(2);
        assertThat(calls).hasSize(5);
    }
}
