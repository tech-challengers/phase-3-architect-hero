package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchedulingResponseTest {

    private static final Instant NOW = Instant.parse("2026-01-10T12:00:00Z");
    private static final Duration LEASE = Duration.ofMinutes(1);

    private SchedulingResponse pending() {
        return SchedulingResponse.create(UUID.randomUUID(), UUID.randomUUID(), AppointmentStatus.CONFIRMADO, NOW);
    }

    @Test
    void startsPendingAndDueImmediately() {
        SchedulingResponse r = pending();
        assertThat(r.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
        assertThat(r.getNextAttemptAt()).isEqualTo(NOW);
        assertThat(r.getAttempts()).isZero();
    }

    @Test
    void onlyConfirmedOrCancelledAreAccepted() {
        assertThatThrownBy(() -> SchedulingResponse.create(UUID.randomUUID(), UUID.randomUUID(),
                AppointmentStatus.AGENDADO, NOW)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deliveryIsRecorded() {
        SchedulingResponse r = pending();
        r.reserve(NOW, LEASE);
        r.markDelivered(NOW.plusSeconds(2));
        assertThat(r.getStatus()).isEqualTo(ResponseDeliveryStatus.ENTREGUE);
        assertThat(r.getDeliveredAt()).isEqualTo(NOW.plusSeconds(2));
        assertThat(r.getAttempts()).isEqualTo(1);
    }

    @Test
    void temporaryFailureSchedulesNextAttemptAndReleasesLease() {
        SchedulingResponse r = pending();
        r.reserve(NOW, LEASE);
        r.scheduleRetry("HTTP 503", NOW.plusSeconds(30), NOW);
        assertThat(r.getStatus()).isEqualTo(ResponseDeliveryStatus.PENDENTE);
        assertThat(r.getAttempts()).isEqualTo(1);
        assertThat(r.getLeaseUntil()).isNull();
        assertThatThrownBy(() -> r.reserve(NOW.plusSeconds(10), LEASE)).isInstanceOf(BusinessRuleException.class);
        r.reserve(NOW.plusSeconds(30), LEASE);
    }

    @Test
    void definitiveRefusalStopsRetriesAndKeepsReason() {
        SchedulingResponse r = pending();
        r.refuse("consulta já cancelada", NOW);
        assertThat(r.getStatus()).isEqualTo(ResponseDeliveryStatus.RECUSADA);
        assertThat(r.getLastError()).isEqualTo("consulta já cancelada");
        assertThatThrownBy(() -> r.reserve(NOW, LEASE)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void expiresWhenAppointmentStarts() {
        SchedulingResponse r = pending();
        r.expire("consulta iniciada", NOW);
        assertThat(r.getStatus()).isEqualTo(ResponseDeliveryStatus.EXPIRADA);
        assertThatThrownBy(() -> r.markDelivered(NOW)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void activeLeaseBlocksAnotherReservation() {
        SchedulingResponse r = pending();
        r.reserve(NOW, LEASE);
        assertThatThrownBy(() -> r.reserve(NOW.plusSeconds(30), LEASE)).isInstanceOf(BusinessRuleException.class);
        r.reserve(NOW.plus(LEASE), LEASE);
    }
}
