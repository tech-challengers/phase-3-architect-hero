package br.com.architecthero.notification.domain.model;

import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-01-10T12:00:00Z");
    private static final Duration LEASE = Duration.ofMinutes(2);

    private EmailDelivery pending() {
        return EmailDelivery.create(UUID.randomUUID(), UUID.randomUUID(), EmailType.CONFIRMACAO, NOW,
                UUID.randomUUID(), NOW);
    }

    @Test
    void sendsSuccessfully() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        assertThat(d.getStatus()).isEqualTo(EmailStatus.ENVIANDO);
        assertThat(d.getLeaseUntil()).isEqualTo(NOW.plus(LEASE));
        d.markSent(NOW.plusSeconds(1));
        assertThat(d.getStatus()).isEqualTo(EmailStatus.ENVIADO);
        assertThat(d.getSentAt()).isEqualTo(NOW.plusSeconds(1));
        assertThat(d.getLeaseUntil()).isNull();
    }

    @Test
    void temporaryFailureWaitsForRetryAndCountsAttempt() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        d.markRetryPending("MailSendException", NOW);
        assertThat(d.getStatus()).isEqualTo(EmailStatus.AGUARDANDO_RETRY);
        assertThat(d.getAttempts()).isEqualTo(1);
        assertThat(d.getLastError()).isEqualTo("MailSendException");
        d.reserve(NOW.plusSeconds(30), LEASE);
        assertThat(d.getStatus()).isEqualTo(EmailStatus.ENVIANDO);
    }

    @Test
    void limitReachedMarksFailed() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        d.markRetryPending("erro", NOW);
        d.markFailed("limite atingido", NOW);
        assertThat(d.getStatus()).isEqualTo(EmailStatus.FALHOU);
        assertThat(d.getAttempts()).isEqualTo(1);
        assertThat(d.getLastError()).isEqualTo("limite atingido");
        assertThatThrownBy(() -> d.reserve(NOW, LEASE)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void discardsWhatWasNotSent() {
        for (EmailStatus status : new EmailStatus[]{EmailStatus.PENDENTE, EmailStatus.ENVIANDO, EmailStatus.AGUARDANDO_RETRY}) {
            EmailDelivery d = pending();
            if (status != EmailStatus.PENDENTE) {
                d.reserve(NOW, LEASE);
            }
            if (status == EmailStatus.AGUARDANDO_RETRY) {
                d.markRetryPending("erro", NOW);
            }
            assertThat(d.isDiscardable()).isTrue();
            d.discard(NOW);
            assertThat(d.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
        }
    }

    @Test
    void sentEmailCannotBeDiscarded() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        d.markSent(NOW);
        assertThat(d.isDiscardable()).isFalse();
        assertThatThrownBy(() -> d.discard(NOW)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void discardingTwiceIsHarmless() {
        EmailDelivery d = pending();
        d.discard(NOW);
        d.discard(NOW);
        assertThat(d.getStatus()).isEqualTo(EmailStatus.DESCARTADO);
    }

    @Test
    void expiredLeaseCanBeResumedButActiveLeaseCannot() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        assertThatThrownBy(() -> d.reserve(NOW.plusSeconds(60), LEASE)).isInstanceOf(BusinessRuleException.class);
        d.reserve(NOW.plus(LEASE), LEASE);
        assertThat(d.getLeaseUntil()).isEqualTo(NOW.plus(LEASE).plus(LEASE));
    }

    @Test
    void sentOrInProgressCountsAsSent() {
        EmailDelivery d = pending();
        assertThat(d.countsAsSent()).isFalse();
        d.reserve(NOW, LEASE);
        assertThat(d.countsAsSent()).isTrue();
        d.markSent(NOW);
        assertThat(d.countsAsSent()).isTrue();
    }

    @Test
    void errorMessageIsTruncated() {
        EmailDelivery d = pending();
        d.reserve(NOW, LEASE);
        d.markRetryPending("x".repeat(900), NOW);
        assertThat(d.getLastError()).hasSize(500);
    }

    @Test
    void cannotMarkSentWithoutReservation() {
        assertThatThrownBy(() -> pending().markSent(NOW)).isInstanceOf(BusinessRuleException.class);
    }
}
