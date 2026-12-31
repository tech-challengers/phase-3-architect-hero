package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.notification.application.model.RespondResult;
import br.com.architecthero.notification.application.model.ResponseAction;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.exception.OptimisticConflictException;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.infrastructure.security.HmacResponseTokenAdapter;
import br.com.architecthero.notification.support.Fakes;
import br.com.architecthero.notification.support.UuidAssertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RespondNotificationUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));

    private final HmacResponseTokenAdapter tokens = new HmacResponseTokenAdapter("segredo-de-teste");
    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private Fakes.InMemorySchedulingResponses responses;
    private Fakes.InMemoryEmails emails;
    private RespondNotificationUseCase useCase;
    private Notification notification;

    @BeforeEach
    void setUp() {
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        responses = new Fakes.InMemorySchedulingResponses();
        emails = new Fakes.InMemoryEmails();
        useCase = new RespondNotificationUseCase(notifications, responses, emails, tokens,
                new Fakes.DirectTransactionRunner(), clock);
        notification = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A",
                        "unidade@example.test"),
                NOW, "corr", NOW));
    }

    private RespondResult respond(ResponseAction action) {
        return useCase.execute(new RespondNotificationUseCase.Command(
                notification.getId(), tokens.generate(notification.getId()), action));
    }

    private static void assertRefused(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ConflictException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    @Test
    void ca04_confirmingChangesTheStatusAndCreatesOneResponseForTheScheduling() {
        RespondResult result = respond(ResponseAction.CONFIRM);

        assertThat(result.confirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(result.appointmentId()).isEqualTo(notification.getAppointmentId());
        List<SchedulingResponse> created = List.copyOf(responses.store.values());
        assertThat(created).hasSize(1);
        assertThat(created.get(0).getResponse()).isEqualTo(AppointmentStatus.CONFIRMADO);
        assertThat(created.get(0).getNotificationId()).isEqualTo(notification.getId());
        UuidAssertions.assertAllVersion7(List.of(created.get(0).getId()));
    }

    @Test
    void ca05_abortingChangesTheStatusAndCreatesACancellationResponse() {
        RespondResult result = respond(ResponseAction.ABORT);

        assertThat(result.confirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(responses.store.values()).singleElement()
                .satisfies(r -> assertThat(r.getResponse()).isEqualTo(AppointmentStatus.CANCELADO));
    }

    @Test
    void ca06_repeatingTheSameResponseSucceedsWithoutANewResponseForTheScheduling() {
        respond(ResponseAction.CONFIRM);
        RespondResult again = respond(ResponseAction.CONFIRM);

        assertThat(again.confirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(responses.store).hasSize(1);
    }

    @Test
    void ca07_confirmingAnAbortedNotificationIsRefused() {
        respond(ResponseAction.ABORT);
        assertRefused(() -> respond(ResponseAction.CONFIRM), "NOTIFICATION_ALREADY_ABORTED");
        assertThat(notification.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(responses.store).hasSize(1);
    }

    @Test
    void ca17_abortingAConfirmedNotificationIsRefusedAndCarriesTheUnitContact() {
        respond(ResponseAction.CONFIRM);

        assertThatThrownBy(() -> respond(ResponseAction.ABORT)).isInstanceOfSatisfying(ConflictException.class, ex -> {
            assertThat(ex.getCode()).isEqualTo("NOTIFICATION_ALREADY_CONFIRMED");
            assertThat(ex.getDetails()).containsEntry(RespondNotificationUseCase.UNIT_CONTACT_EMAIL, "unidade@example.test");
        });
        assertThat(notification.getConfirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(responses.store).hasSize(1);
    }

    @Test
    void responseAtTheExactStartTimeIsRefused() {
        clock.set(STARTS_AT.minusSeconds(1));
        respond(ResponseAction.CONFIRM);
        responses.store.clear();

        Notification other = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
        clock.set(STARTS_AT);
        assertRefused(() -> useCase.execute(new RespondNotificationUseCase.Command(
                other.getId(), tokens.generate(other.getId()), ResponseAction.CONFIRM)), "APPOINTMENT_STARTED");
        assertThat(responses.store).isEmpty();
    }

    @Test
    void cancelledAppointmentRefusesBothResponses() {
        notification.cancelByScheduling(NOW.plusSeconds(1), "c", NOW);
        assertRefused(() -> respond(ResponseAction.CONFIRM), "APPOINTMENT_CANCELLED");
        assertRefused(() -> respond(ResponseAction.ABORT), "APPOINTMENT_CANCELLED");
        assertThat(responses.store).isEmpty();
    }

    @Test
    void invalidTokenIsTreatedAsNotFoundAndChangesNothing() {
        assertThatThrownBy(() -> useCase.execute(new RespondNotificationUseCase.Command(
                notification.getId(), "errado", ResponseAction.CONFIRM))).isInstanceOf(EntityNotFoundException.class);
        assertThat(notification.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        assertThat(responses.store).isEmpty();
    }

    @Test
    void versionConflictIsRetriedAfterRereadingTheState() {
        notifications.conflictsToSimulate = 2;
        assertThat(respond(ResponseAction.CONFIRM).confirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(responses.store).hasSize(1);
    }

    @Test
    void persistentVersionConflictEndsAsRefusal() {
        notifications.conflictsToSimulate = 10;
        assertThatThrownBy(() -> respond(ResponseAction.CONFIRM)).isInstanceOf(OptimisticConflictException.class);
        assertThat(responses.store).isEmpty();
    }

    private EmailDelivery reminder() {
        return emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(), EmailType.LEMBRETE,
                STARTS_AT.minus(Duration.ofHours(24)), UUID.randomUUID(), NOW));
    }

    @Test
    void ca05_abortingRemovesTheReminderAndAnyUnsentEmail() {
        EmailDelivery reminder = reminder();
        EmailDelivery waitingRetry = emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(),
                EmailType.CONFIRMACAO, NOW, UUID.randomUUID(), NOW));
        waitingRetry.reserve(NOW, Duration.ofMinutes(2));
        waitingRetry.markRetryPending("MailSendException", NOW);

        respond(ResponseAction.ABORT);

        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
        assertThat(waitingRetry.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void abortingDoesNotTouchEmailsThatWereSentOrAreBeingSent() {
        EmailDelivery sent = emails.save(EmailDelivery.create(UUID.randomUUID(), notification.getId(),
                EmailType.CONFIRMACAO, NOW, UUID.randomUUID(), NOW));
        sent.reserve(NOW, Duration.ofMinutes(2));
        sent.markSent(NOW);
        EmailDelivery sending = reminder();
        sending.reserve(NOW.plus(Duration.ofDays(2)), Duration.ofMinutes(2));

        respond(ResponseAction.ABORT);

        assertThat(sent.getStatus()).isEqualTo(EmailStatus.ENVIADO);
        assertThat(sending.getStatus()).isEqualTo(EmailStatus.ENVIANDO);
    }

    @Test
    void confirmingKeepsTheReminder() {
        EmailDelivery reminder = reminder();
        respond(ResponseAction.CONFIRM);
        assertThat(reminder.getStatus()).isEqualTo(EmailStatus.PENDENTE);
    }
}
