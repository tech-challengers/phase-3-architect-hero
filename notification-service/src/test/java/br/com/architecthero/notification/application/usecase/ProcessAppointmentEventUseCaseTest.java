package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.support.EventFixtures;
import br.com.architecthero.notification.support.UuidAssertions;
import br.com.architecthero.notification.support.Fakes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProcessAppointmentEventUseCaseTest {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");

    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private Fakes.InMemoryEmails emails;
    private ProcessAppointmentEventUseCase useCase;

    @BeforeEach
    void setUp() {
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        emails = new Fakes.InMemoryEmails();
        useCase = new ProcessAppointmentEventUseCase(notifications, emails, new Fakes.InMemoryProcessedEvents(),
                new Fakes.DirectTransactionRunner(), clock);
    }

    private static LocalDateTime inZone(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZONE);
    }

    private EventEnvelope<AppointmentEventPayload> createdIn(Duration fromNow, UUID appointmentId) {
        return EventFixtures.created(NOW, appointmentId, inZone(NOW.plus(fromNow)));
    }

    private EmailDelivery email(Notification n, EmailType type) {
        return emails.findByNotificationIdAndType(n.getId(), type).orElse(null);
    }

    @Test
    void ca01_futureAppointmentCreatesPendingNotificationAndConfirmationEmail() {
        UUID appointmentId = UUID.randomUUID();
        List<UUID> toSend = useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        assertThat(n.getStartsAt()).isEqualTo(NOW.plus(Duration.ofDays(3)));
        assertThat(n.getDetails().unitAddress()).isEqualTo("Rua das Flores, 100 - Centro, São Paulo/SP, CEP 01001000");

        EmailDelivery confirmation = email(n, EmailType.CONFIRMACAO);
        assertThat(confirmation.getStatus()).isEqualTo(EmailStatus.PENDENTE);
        assertThat(confirmation.getDueAt()).isEqualTo(NOW);
        assertThat(toSend).containsExactly(confirmation.getId());
    }

    @Test
    void appointmentDateTimeIsInterpretedInSaoPauloZone() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(EventFixtures.created(NOW, appointmentId, LocalDateTime.of(2026, 3, 20, 10, 0)));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getStartsAt()).isEqualTo(Instant.parse("2026-03-20T13:00:00Z"));
    }

    @Test
    void ca01_reminderIsScheduled24HoursBeforeWhenMoreThan24HoursAway() {
        UUID appointmentId = UUID.randomUUID();
        List<UUID> toSend = useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();

        EmailDelivery reminder = email(n, EmailType.LEMBRETE);
        assertThat(reminder.getDueAt()).isEqualTo(n.getStartsAt().minus(Duration.ofHours(24)));
        assertThat(toSend).doesNotContain(reminder.getId());
    }

    @Test
    void ca12_noReminderWithin24HoursIncludingExactly24() {
        for (Duration away : new Duration[]{Duration.ofHours(10), Duration.ofHours(24)}) {
            UUID appointmentId = UUID.randomUUID();
            useCase.execute(createdIn(away, appointmentId));
            Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
            assertThat(email(n, EmailType.CONFIRMACAO)).isNotNull();
            assertThat(email(n, EmailType.LEMBRETE)).isNull();
        }
    }

    @Test
    void ca12_reminderIsScheduledWith24HoursAndOneMinute() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofHours(24).plusMinutes(1), appointmentId));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(email(n, EmailType.LEMBRETE)).isNotNull();
    }

    @Test
    void pastAppointmentCreatesNotificationWithoutEmails() {
        UUID appointmentId = UUID.randomUUID();
        List<UUID> toSend = useCase.execute(createdIn(Duration.ofHours(-2), appointmentId));
        assertThat(notifications.findByAppointmentId(appointmentId)).isPresent();
        assertThat(emails.all()).isEmpty();
        assertThat(toSend).isEmpty();
    }

    @Test
    void ca02_sameEventIdProcessedTwiceCreatesNothingNew() {
        UUID appointmentId = UUID.randomUUID();
        EventEnvelope<AppointmentEventPayload> event = createdIn(Duration.ofDays(3), appointmentId);
        useCase.execute(event);
        useCase.execute(event);

        assertThat(notifications.store).hasSize(1);
        assertThat(emails.all()).hasSize(2);
    }

    @Test
    void repeatedEventStillReturnsEmailsThatWereNotSentYet() {
        UUID appointmentId = UUID.randomUUID();
        EventEnvelope<AppointmentEventPayload> event = createdIn(Duration.ofDays(3), appointmentId);
        List<UUID> first = useCase.execute(event);
        assertThat(useCase.execute(event)).isEqualTo(first);

        EmailDelivery confirmation = emails.findById(first.get(0)).orElseThrow();
        confirmation.reserve(NOW, Duration.ofMinutes(2));
        confirmation.markSent(NOW);
        assertThat(useCase.execute(event)).isEmpty();
    }

    @Test
    void ca09_statusUpdateToConfirmedSendsNoEmail() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        int emailsBefore = emails.all().size();

        List<UUID> toSend = useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, NOW.plusSeconds(60),
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.CONFIRMADO, "maria@example.test")));

        assertThat(toSend).isEmpty();
        assertThat(emails.all()).hasSize(emailsBefore);
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getAppointmentStatus()).isEqualTo(AppointmentStatus.CONFIRMADO);
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
    }

    @Test
    void staleEventDoesNotChangeTheNotification() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, NOW.plusSeconds(60),
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.CONFIRMADO, "maria@example.test")));

        useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, NOW.plusSeconds(30),
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.AGENDADO, "maria@example.test")));

        assertThat(notifications.findByAppointmentId(appointmentId).orElseThrow().getAppointmentStatus())
                .isEqualTo(AppointmentStatus.CONFIRMADO);
    }

    @Test
    void updateForUnknownAppointmentIsIgnored() {
        UUID appointmentId = UUID.randomUUID();
        List<UUID> toSend = useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, NOW,
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.CONFIRMADO, "maria@example.test")));
        assertThat(toSend).isEmpty();
        assertThat(notifications.store).isEmpty();
    }

    @Test
    void creationForExistingAppointmentCreatesNoDuplicateEmails() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        List<UUID> toSend = useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        assertThat(toSend).isEmpty();
        assertThat(emails.all()).hasSize(2);
    }

    @Test
    void invalidEventsAreRejectedWithoutPersonalDataInTheMessage() {
        for (String email : new String[]{null, "", "sem-arroba"}) {
            EventEnvelope<AppointmentEventPayload> event = EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, NOW,
                    EventFixtures.payload(UUID.randomUUID(), inZone(NOW.plus(Duration.ofDays(3))),
                            AppointmentStatus.AGENDADO, email));
            assertThatThrownBy(() -> useCase.execute(event))
                    .isInstanceOf(ValidationException.class)
                    .hasMessageNotContaining("sem-arroba");
        }
        assertThat(notifications.store).isEmpty();
    }

    @Test
    void generatedIdsAreMonotonicUuidV7() {
        List<UUID> generated = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            UUID appointmentId = UUID.randomUUID();
            useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
            Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
            generated.add(n.getId());
            generated.add(email(n, EmailType.CONFIRMACAO).getId());
            generated.add(email(n, EmailType.LEMBRETE).getId());
        }
        UuidAssertions.assertAllVersion7(generated);
        UuidAssertions.assertStrictlyIncreasing(generated);
    }

    // ---- Cancelamento e encerramento ----

    private EventEnvelope<AppointmentEventPayload> cancelledByUpdate(UUID appointmentId, Instant occurredAt) {
        return EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, occurredAt,
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.CANCELADO, "maria@example.test"));
    }

    /** O Scheduling pode emitir a exclusão com o último status da consulta, sem {@code CANCELADO}. */
    private EventEnvelope<AppointmentEventPayload> deleted(UUID appointmentId, Instant occurredAt) {
        return EventFixtures.envelope(EventTypes.APPOINTMENT_DELETED, occurredAt,
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.AGENDADO, "maria@example.test"));
    }

    private UUID createWithConfirmationSent() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        EmailDelivery confirmation = email(n, EmailType.CONFIRMACAO);
        confirmation.reserve(NOW, Duration.ofMinutes(2));
        confirmation.markSent(NOW);
        return appointmentId;
    }

    @Test
    void ca10_cancellationByUpdateDiscardsTheReminderAndAbortsTheNotification() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAbortedBy()).isEqualTo(br.com.architecthero.notification.domain.enums.AbortedBy.SCHEDULING);
        assertThat(email(n, EmailType.LEMBRETE).getStatus()).isEqualTo(EmailStatus.DESCARTADO);
        assertThat(email(n, EmailType.CONFIRMACAO).getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void ca10_cancellationByDeletionIsDetectedEvenWithoutCancelledStatus() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        useCase.execute(deleted(appointmentId, NOW.plusSeconds(60)));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(email(n, EmailType.LEMBRETE).getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void cancellationWithNothingSentBeforeCreatesNoCancellationEmail() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        List<UUID> toSend = useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(email(n, EmailType.CANCELAMENTO)).isNull();
        assertThat(toSend).isEmpty();
    }

    @Test
    void ca08_cancellationAfterAnEmailWasSentCreatesTheCancellationEmailToSend() {
        UUID appointmentId = createWithConfirmationSent();

        List<UUID> toSend = useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        EmailDelivery cancellation = email(n, EmailType.CANCELAMENTO);
        assertThat(cancellation.getStatus()).isEqualTo(EmailStatus.PENDENTE);
        assertThat(cancellation.getDueAt()).isEqualTo(NOW);
        assertThat(toSend).containsExactly(cancellation.getId());
        assertThat(email(n, EmailType.CONFIRMACAO).getStatus()).isEqualTo(EmailStatus.ENVIADO);
        assertThat(email(n, EmailType.LEMBRETE).getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void ca19_cancellationAfterThePatientAbortedSendsNoEmail() {
        UUID appointmentId = createWithConfirmationSent();
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        n.abort(NOW);

        List<UUID> toSend = useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        assertThat(email(n, EmailType.CANCELAMENTO)).isNull();
        assertThat(toSend).isEmpty();
        assertThat(n.getAbortedBy()).isEqualTo(br.com.architecthero.notification.domain.enums.AbortedBy.PACIENTE);
    }

    @Test
    void ca21_confirmationStillWaitingForRetryIsDiscardedAndNoCancellationEmailIsSent() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        EmailDelivery confirmation = email(n, EmailType.CONFIRMACAO);
        confirmation.reserve(NOW, Duration.ofMinutes(2));
        confirmation.markRetryPending("MailSendException", NOW);

        List<UUID> toSend = useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        assertThat(confirmation.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
        assertThat(email(n, EmailType.CANCELAMENTO)).isNull();
        assertThat(toSend).isEmpty();
    }

    @Test
    void anEmailBeingSentCountsAsSent() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(createdIn(Duration.ofDays(3), appointmentId));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        email(n, EmailType.CONFIRMACAO).reserve(NOW, Duration.ofMinutes(2));

        useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));

        assertThat(email(n, EmailType.CANCELAMENTO)).isNotNull();
        assertThat(email(n, EmailType.CONFIRMACAO).getStatus()).isEqualTo(EmailStatus.ENVIANDO);
    }

    @Test
    void cancellationAfterTheAppointmentStartedSendsNoEmail() {
        UUID appointmentId = createWithConfirmationSent();
        clock.set(NOW.plus(Duration.ofDays(3)));

        List<UUID> toSend = useCase.execute(cancelledByUpdate(appointmentId, NOW.plus(Duration.ofDays(3))));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(email(n, EmailType.CANCELAMENTO)).isNull();
        assertThat(toSend).isEmpty();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
    }

    @Test
    void bothCancellationFormatsForTheSameAppointmentSendASingleEmail() {
        UUID appointmentId = createWithConfirmationSent();

        List<UUID> first = useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));
        List<UUID> second = useCase.execute(deleted(appointmentId, NOW.plusSeconds(61)));

        assertThat(first).hasSize(1);
        assertThat(second).isEmpty();
        assertThat(emails.all().stream().filter(e -> e.getType() == EmailType.CANCELAMENTO)).hasSize(1);
    }

    @Test
    void ca15_olderEventAfterTheCancellationChangesNothing() {
        UUID appointmentId = createWithConfirmationSent();
        useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));
        int emailsBefore = emails.all().size();

        List<UUID> toSend = useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, NOW.plusSeconds(30),
                EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                        AppointmentStatus.CONFIRMADO, "maria@example.test")));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAppointmentStatus()).isEqualTo(AppointmentStatus.CANCELADO);
        assertThat(toSend).isEmpty();
        assertThat(emails.all()).hasSize(emailsBefore);
    }

    @Test
    void ca15_cancellationBeforeCreationBornsAbortedAndTheLateCreationSendsNothing() {
        UUID appointmentId = UUID.randomUUID();

        useCase.execute(cancelledByUpdate(appointmentId, NOW.plusSeconds(60)));
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(emails.all()).isEmpty();

        List<UUID> toSend = useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        assertThat(toSend).isEmpty();
        assertThat(emails.all()).isEmpty();
        assertThat(notifications.store).hasSize(1);
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
    }

    @Test
    void creationWithTheSameTimestampAsTheCancellationDoesNotReviveTheAppointment() {
        UUID appointmentId = UUID.randomUUID();
        useCase.execute(cancelledByUpdate(appointmentId, NOW));

        List<UUID> toSend = useCase.execute(createdIn(Duration.ofDays(3), appointmentId));

        assertThat(toSend).isEmpty();
        assertThat(emails.all()).isEmpty();
        assertThat(notifications.findByAppointmentId(appointmentId).orElseThrow().getAppointmentStatus())
                .isEqualTo(AppointmentStatus.CANCELADO);
    }

    @Test
    void rf10_completedAppointmentDiscardsUnsentEmailsAndRefusesTheLink() {
        for (AppointmentStatus closed : new AppointmentStatus[]{AppointmentStatus.CONCLUIDO, AppointmentStatus.NAO_COMPARECEU}) {
            UUID appointmentId = createWithConfirmationSent();

            List<UUID> toSend = useCase.execute(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED,
                    NOW.plusSeconds(60), EventFixtures.payload(appointmentId, inZone(NOW.plus(Duration.ofDays(3))),
                            closed, "maria@example.test")));

            Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
            assertThat(toSend).isEmpty();
            assertThat(n.getAppointmentStatus()).isEqualTo(closed);
            assertThat(n.isClosed()).isTrue();
            assertThat(email(n, EmailType.LEMBRETE).getStatus()).isEqualTo(EmailStatus.DESCARTADO);
            assertThat(email(n, EmailType.CONFIRMACAO).getStatus()).isEqualTo(EmailStatus.ENVIADO);
            assertThat(email(n, EmailType.CANCELAMENTO)).isNull();
        }
    }

    @Test
    void rf08_rescheduleWorksInBothOrdersAndTheTwoAppointmentsAreIndependent() {
        for (boolean cancelFirst : new boolean[]{true, false}) {
            UUID original = createWithConfirmationSent();
            UUID rescheduled = UUID.randomUUID();
            EventEnvelope<AppointmentEventPayload> cancel = cancelledByUpdate(original, NOW.plusSeconds(60));
            EventEnvelope<AppointmentEventPayload> create = EventFixtures.created(NOW.plusSeconds(60), rescheduled,
                    inZone(NOW.plus(Duration.ofDays(5))));

            List<UUID> first = useCase.execute(cancelFirst ? cancel : create);
            List<UUID> second = useCase.execute(cancelFirst ? create : cancel);

            Notification originalN = notifications.findByAppointmentId(original).orElseThrow();
            Notification newN = notifications.findByAppointmentId(rescheduled).orElseThrow();
            assertThat(originalN.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
            assertThat(newN.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
            assertThat(email(originalN, EmailType.CANCELAMENTO)).isNotNull();
            assertThat(email(newN, EmailType.CONFIRMACAO).getStatus()).isEqualTo(EmailStatus.PENDENTE);
            assertThat(first.size() + second.size()).isEqualTo(2);
        }
    }
}
