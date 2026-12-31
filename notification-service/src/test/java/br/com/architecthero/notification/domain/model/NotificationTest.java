package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationTest {

    private static final Instant NOW = Instant.parse("2026-01-10T12:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));
    private static final AppointmentDetails DETAILS = new AppointmentDetails(
            "Paciente", "p@example.test", "Paciente", "Dra. Ana", "Unidade Centro", "Rua A, 10", "unidade@example.test");

    private Notification pending() {
        return Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT, AppointmentStatus.AGENDADO,
                DETAILS, NOW, "corr-1", NOW);
    }

    private static void assertConflict(Runnable action, String code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ConflictException.class,
                ex -> assertThat(ex.getCode()).isEqualTo(code));
    }

    @Test
    void newNotificationStartsPending() {
        Notification n = pending();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        assertThat(n.getAbortedBy()).isNull();
        assertThat(n.getRespondedAt()).isNull();
    }

    @Test
    void pendingCanBeConfirmed() {
        Notification n = pending();
        assertThat(n.confirm(NOW)).isTrue();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
        assertThat(n.getRespondedAt()).isEqualTo(NOW);
    }

    @Test
    void pendingCanBeAbortedByPatient() {
        Notification n = pending();
        assertThat(n.abort(NOW)).isTrue();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAbortedBy()).isEqualTo(AbortedBy.PACIENTE);
    }

    @Test
    void repeatingTheSameResponseHasNoEffect() {
        Notification confirmed = pending();
        confirmed.confirm(NOW);
        assertThat(confirmed.confirm(NOW.plusSeconds(5))).isFalse();
        assertThat(confirmed.getRespondedAt()).isEqualTo(NOW);

        Notification aborted = pending();
        aborted.abort(NOW);
        assertThat(aborted.abort(NOW.plusSeconds(5))).isFalse();
    }

    @Test
    void confirmedCannotBeAborted() {
        Notification n = pending();
        n.confirm(NOW);
        assertConflict(() -> n.abort(NOW), "NOTIFICATION_ALREADY_CONFIRMED");
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.CONFIRMADA);
    }

    @Test
    void abortedByPatientCannotBeConfirmed() {
        Notification n = pending();
        n.abort(NOW);
        assertConflict(() -> n.confirm(NOW), "NOTIFICATION_ALREADY_ABORTED");
    }

    @Test
    void cancelledBySchedulingRefusesBothResponses() {
        Notification n = pending();
        n.cancelByScheduling(NOW.plusSeconds(1), "corr-2", NOW);
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAbortedBy()).isEqualTo(AbortedBy.SCHEDULING);
        assertConflict(() -> n.confirm(NOW), "APPOINTMENT_CANCELLED");
        assertConflict(() -> n.abort(NOW), "APPOINTMENT_CANCELLED");
    }

    @Test
    void cancellationAfterPatientAbortKeepsAbortedByPatient() {
        Notification n = pending();
        n.abort(NOW);
        n.cancelByScheduling(NOW.plusSeconds(1), "corr-2", NOW);
        assertThat(n.getAbortedBy()).isEqualTo(AbortedBy.PACIENTE);
        assertThat(n.getAppointmentStatus()).isEqualTo(AppointmentStatus.CANCELADO);
    }

    @Test
    void cancellationOfConfirmedAppointmentAbortsBySchedulingKeepingRespondedAt() {
        Notification n = pending();
        n.confirm(NOW);
        n.cancelByScheduling(NOW.plusSeconds(1), "corr-2", NOW);
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAbortedBy()).isEqualTo(AbortedBy.SCHEDULING);
    }

    @Test
    void closedAppointmentsRefuseResponses() {
        for (AppointmentStatus status : new AppointmentStatus[]{AppointmentStatus.CONCLUIDO, AppointmentStatus.NAO_COMPARECEU}) {
            Notification n = pending();
            n.applyUpdate(STARTS_AT, status, DETAILS, NOW.plusSeconds(1), "c", NOW);
            assertThat(n.isClosed()).isTrue();
            assertConflict(() -> n.confirm(NOW), "APPOINTMENT_CLOSED");
            assertConflict(() -> n.abort(NOW), "APPOINTMENT_CLOSED");
        }
    }

    @Test
    void startedAppointmentRefusesResponsesAtExactStartTime() {
        Notification n = pending();
        assertThat(n.hasStarted(STARTS_AT.minusSeconds(1))).isFalse();
        assertThat(n.hasStarted(STARTS_AT)).isTrue();
        assertConflict(() -> n.confirm(STARTS_AT), "APPOINTMENT_STARTED");
        assertConflict(() -> n.abort(STARTS_AT.plusSeconds(1)), "APPOINTMENT_STARTED");
    }

    @Test
    void confirmingAConfirmedNotificationIsStillSuccessfulEvenAfterStart() {
        Notification n = pending();
        n.confirm(NOW);
        assertThat(n.confirm(STARTS_AT.plusSeconds(1))).isFalse();
    }

    @Test
    void staleEventsAreDetected() {
        Notification n = pending();
        assertThat(n.isStale(NOW.minusSeconds(1))).isTrue();
        assertThat(n.isStale(NOW)).isFalse();
        assertThat(n.isStale(NOW.plusSeconds(1))).isFalse();
    }

    @Test
    void cancellationBeforeCreationBornAborted() {
        Notification n = Notification.createAborted(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT, DETAILS, NOW, "c", NOW);
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(n.getAbortedBy()).isEqualTo(AbortedBy.SCHEDULING);
        assertThat(n.getAppointmentStatus()).isEqualTo(AppointmentStatus.CANCELADO);
    }
}
