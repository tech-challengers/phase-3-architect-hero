package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.NotificationMessage;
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

class DispatchRemindersUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));
    private static final Instant REMINDER_DUE = STARTS_AT.minus(Duration.ofHours(24));

    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private Fakes.InMemoryEmails emails;
    private final List<NotificationMessage> sent = new ArrayList<>();
    private RuntimeException failure;
    private DispatchRemindersUseCase useCase;
    private Notification notification;
    private EmailDelivery reminder;

    @BeforeEach
    void setUp() {
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        emails = new Fakes.InMemoryEmails();
        Fakes.DirectTransactionRunner tx = new Fakes.DirectTransactionRunner();
        SendEmailUseCase sendEmail = new SendEmailUseCase(emails, notifications, message -> {
            if (failure != null) {
                throw failure;
            }
            sent.add(message);
        }, new HmacResponseTokenAdapter("segredo-de-teste"), tx, clock, "http://localhost:8084");
        useCase = new DispatchRemindersUseCase(emails, sendEmail, tx, clock);

        notification = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A",
                        "unidade@example.test"),
                NOW, "corr-lembrete", NOW));
        reminder = emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(), EmailType.LEMBRETE,
                REMINDER_DUE, UUID.randomUUID(), NOW));
    }

    @Test
    void doesNothingBeforeTheReminderIsDue() {
        assertThat(useCase.execute(50).processed()).isZero();
        clock.set(REMINDER_DUE.minusSeconds(1));
        assertThat(useCase.execute(50).processed()).isZero();
        assertThat(sent).isEmpty();
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.PENDENTE);
    }

    @Test
    void sendsTheReminderExactlyOnceWhenItBecomesDue() {
        clock.set(REMINDER_DUE);

        assertThat(useCase.execute(50).processed()).isEqualTo(1);
        assertThat(useCase.execute(50).processed()).isZero();

        assertThat(sent).hasSize(1);
        assertThat(sent.get(0).type()).isEqualTo(EmailType.LEMBRETE);
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.ENVIADO);
    }

    @Test
    void pendingPatientReceivesTheLinkToRespond() {
        clock.set(REMINDER_DUE);
        useCase.execute(50);
        assertThat(sent.get(0).responseLink())
                .startsWith("http://localhost:8084/api/v1/notifications/" + notification.getId() + "?token=");
    }

    @Test
    void confirmedPatientReceivesNoLinkButTheUnitContact() {
        notification.confirm(NOW);
        clock.set(REMINDER_DUE);
        useCase.execute(50);

        assertThat(sent.get(0).responseLink()).isNull();
        assertThat(sent.get(0).unitContactEmail()).isEqualTo("unidade@example.test");
    }

    @Test
    void rf20_reminderMissedWhileTheServiceWasDownIsSentOnReturnIfTheAppointmentHasNotStarted() {
        clock.set(STARTS_AT.minusSeconds(1));
        assertThat(useCase.execute(50).processed()).isEqualTo(1);
        assertThat(sent).hasSize(1);
    }

    @Test
    void reminderIsNotSentOnceTheAppointmentHasStarted() {
        clock.set(STARTS_AT);
        useCase.execute(50);
        assertThat(sent).isEmpty();
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void reminderOfACancelledOrAbortedAppointmentIsDiscarded() {
        notification.cancelByScheduling(NOW.plusSeconds(1), "c", NOW);
        clock.set(REMINDER_DUE);
        useCase.execute(50);
        assertThat(sent).isEmpty();
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void reminderWhoseSendingLeaseExpiredIsResumed() {
        clock.set(REMINDER_DUE);
        reminder.reserve(REMINDER_DUE, SendEmailUseCase.LEASE);

        assertThat(useCase.execute(50).processed()).isZero();

        clock.set(REMINDER_DUE.plus(SendEmailUseCase.LEASE));
        assertThat(useCase.execute(50).processed()).isEqualTo(1);
        assertThat(sent).hasSize(1);
    }

    @Test
    void failureIsReportedWithTheCorrelationIdAndKeepsTheReminderWaitingForRetry() {
        clock.set(REMINDER_DUE);
        failure = new IllegalStateException("falha para maria@example.test");

        DispatchRemindersUseCase.Result result = useCase.execute(50);

        assertThat(result.failures()).singleElement().satisfies(f -> {
            assertThat(f.emailId()).isEqualTo(reminder.getId());
            assertThat(f.error()).isEqualTo("IllegalStateException");
            assertThat(f.correlationId()).isEqualTo("corr-lembrete");
        });
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.AGUARDANDO_RETRY);
        assertThat(useCase.execute(50).processed()).isZero();
    }

    @Test
    void respectsTheBatchSize() {
        for (int i = 0; i < 4; i++) {
            Notification other = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                    AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
            emails.save(EmailDelivery.create(UUID.randomUUID(), other.getId(), EmailType.LEMBRETE, REMINDER_DUE,
                    UUID.randomUUID(), NOW));
        }
        clock.set(REMINDER_DUE);

        assertThat(useCase.execute(3).processed()).isEqualTo(3);
        assertThat(useCase.execute(3).processed()).isEqualTo(2);
        assertThat(sent).hasSize(5);
    }
}
