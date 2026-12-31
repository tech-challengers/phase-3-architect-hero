package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.infrastructure.security.HmacResponseTokenAdapter;
import br.com.architecthero.notification.support.Fakes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SendEmailUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));

    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private Fakes.InMemoryEmails emails;
    private final List<NotificationMessage> sent = new ArrayList<>();
    private RuntimeException failure;
    private SendEmailUseCase useCase;
    private Notification notification;

    @BeforeEach
    void setUp() {
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        emails = new Fakes.InMemoryEmails();
        NotificationSenderPort sender = message -> {
            if (failure != null) {
                throw failure;
            }
            sent.add(message);
        };
        useCase = new SendEmailUseCase(emails, notifications, sender, new HmacResponseTokenAdapter("segredo-de-teste"),
                new Fakes.DirectTransactionRunner(), clock, "http://localhost:8084/");
        notification = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                NOW, "corr", NOW));
    }

    private EmailDelivery pendingConfirmation() {
        return emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(), EmailType.CONFIRMACAO, NOW,
                UUID.randomUUID(), NOW));
    }

    @Test
    void sendsAndMarksAsSent() {
        EmailDelivery delivery = pendingConfirmation();
        SendEmailResult result = useCase.execute(delivery.getId());

        assertThat(result.outcome()).isEqualTo(SendEmailResult.Outcome.SENT);
        assertThat(delivery.getStatus()).isEqualTo(EmailStatus.ENVIADO);
        assertThat(sent).hasSize(1);
        NotificationMessage message = sent.get(0);
        assertThat(message.recipient()).isEqualTo("maria@example.test");
        assertThat(message.responseLink()).startsWith("http://localhost:8084/api/v1/notifications/"
                + notification.getId() + "?token=");
    }

    @Test
    void failureKeepsEmailWaitingForRetryWithoutPersonalDataInTheError() {
        EmailDelivery delivery = pendingConfirmation();
        failure = new IllegalStateException("falha ao enviar para maria@example.test");

        SendEmailResult result = useCase.execute(delivery.getId());

        assertThat(result.isFailure()).isTrue();
        assertThat(delivery.getStatus()).isEqualTo(EmailStatus.AGUARDANDO_RETRY);
        assertThat(delivery.getAttempts()).isEqualTo(1);
        assertThat(delivery.getLastError()).isEqualTo("IllegalStateException").doesNotContain("@");
    }

    @Test
    void retryAfterFailureSendsTheEmail() {
        EmailDelivery delivery = pendingConfirmation();
        failure = new IllegalStateException();
        useCase.execute(delivery.getId());
        failure = null;

        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SENT);
        assertThat(sent).hasSize(1);
    }

    @Test
    void alreadySentEmailIsNotSentAgain() {
        EmailDelivery delivery = pendingConfirmation();
        useCase.execute(delivery.getId());
        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SKIPPED);
        assertThat(sent).hasSize(1);
    }

    @Test
    void emailReservedByAnotherInstanceIsSkippedUntilTheLeaseExpires() {
        EmailDelivery delivery = pendingConfirmation();
        delivery.reserve(NOW, SendEmailUseCase.LEASE);

        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SKIPPED);
        assertThat(sent).isEmpty();

        clock.set(NOW.plus(SendEmailUseCase.LEASE));
        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SENT);
        assertThat(sent).hasSize(1);
    }

    @Test
    void unknownEmailIsSkipped() {
        assertThat(useCase.execute(UUID.randomUUID()).outcome()).isEqualTo(SendEmailResult.Outcome.SKIPPED);
    }

    @Test
    void discardsEmailWhenAppointmentWasCancelled() {
        EmailDelivery delivery = pendingConfirmation();
        notification.cancelByScheduling(NOW.plusSeconds(1), "corr", NOW);

        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.DISCARDED);
        assertThat(delivery.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
        assertThat(sent).isEmpty();
    }

    @Test
    void discardsEmailWhenAppointmentAlreadyStarted() {
        EmailDelivery delivery = pendingConfirmation();
        clock.set(STARTS_AT);

        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.DISCARDED);
        assertThat(sent).isEmpty();
    }

    @Test
    void doesNotSendBeforeTheDueTime() {
        EmailDelivery reminder = emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(),
                EmailType.LEMBRETE, STARTS_AT.minus(Duration.ofHours(24)), UUID.randomUUID(), NOW));
        assertThat(useCase.execute(reminder.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SKIPPED);
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.PENDENTE);
    }

    private EmailDelivery pendingCancellation() {
        return emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(), EmailType.CANCELAMENTO, NOW,
                UUID.randomUUID(), NOW));
    }

    @Test
    void cancellationEmailIsSentWhenTheSchedulingCancelledAndTheAppointmentHasNotStarted() {
        notification.cancelByScheduling(NOW.plusSeconds(1), "corr", NOW);
        EmailDelivery delivery = pendingCancellation();

        assertThat(useCase.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SENT);
        NotificationMessage message = sent.get(0);
        assertThat(message.type()).isEqualTo(EmailType.CANCELAMENTO);
        assertThat(message.appointmentDateTime().toInstant()).isEqualTo(STARTS_AT);
        assertThat(message.doctorName()).isEqualTo("Dra. Ana");
        assertThat(message.responseLink()).isNull();
    }

    @Test
    void cancellationEmailIsDiscardedWhenThePatientAbortedOrTheAppointmentStarted() {
        notification.abort(NOW);
        notification.cancelByScheduling(NOW.plusSeconds(1), "corr", NOW);
        EmailDelivery abortedByPatient = pendingCancellation();
        assertThat(useCase.execute(abortedByPatient.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.DISCARDED);

        Notification other = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
        other.cancelByScheduling(NOW.plusSeconds(1), "c", NOW);
        EmailDelivery late = emails.save(EmailDelivery.create(UUID.randomUUID(), other.getId(), EmailType.CANCELAMENTO,
                NOW, UUID.randomUUID(), NOW));
        clock.set(STARTS_AT);
        assertThat(useCase.execute(late.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.DISCARDED);
        assertThat(sent).isEmpty();
    }
}
