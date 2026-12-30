package br.com.architecthero.notification.infrastructure.persistence;

import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.ProcessedEventRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("local")
@Testcontainers
class RepositoriesTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private static final AppointmentDetails DETAILS = new AppointmentDetails(
            "Paciente", "p@example.test", "Beneficiário", "Dra. Ana", "Unidade Centro", "Rua A, 10", "u@example.test");

    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;
    @Autowired SchedulingResponseRepositoryPort responses;
    @Autowired ProcessedEventRepositoryPort processedEvents;
    @Autowired TransactionRunnerPort transactionRunner;

    private Notification savedNotification() {
        return notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(),
                NOW.plus(Duration.ofDays(3)), AppointmentStatus.AGENDADO, DETAILS, NOW, "corr-1", NOW));
    }

    @Test
    void savesAndReadsNotification() {
        Notification saved = savedNotification();
        assertThat(saved.getVersion()).isEqualTo(0L);

        Notification read = notifications.findById(saved.getId()).orElseThrow();
        assertThat(read.getAppointmentId()).isEqualTo(saved.getAppointmentId());
        assertThat(read.getStartsAt()).isEqualTo(saved.getStartsAt());
        assertThat(read.getDetails()).isEqualTo(DETAILS);
        assertThat(read.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        assertThat(read.getCorrelationId()).isEqualTo("corr-1");
        assertThat(notifications.findByAppointmentId(saved.getAppointmentId())).isPresent();
    }

    @Test
    void persistsPatientResponseAndIncrementsVersion() {
        Notification n = savedNotification();
        n.abort(NOW);
        Notification updated = notifications.save(n);
        assertThat(updated.getVersion()).isEqualTo(1L);
        Notification read = notifications.findById(n.getId()).orElseThrow();
        assertThat(read.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(read.getAbortedBy()).isEqualTo(AbortedBy.PACIENTE);
    }

    @Test
    void concurrentWritesOfTheSameNotificationConflict() {
        Notification saved = savedNotification();
        Notification first = notifications.findById(saved.getId()).orElseThrow();
        Notification second = notifications.findById(saved.getId()).orElseThrow();

        first.confirm(NOW);
        notifications.save(first);

        second.abort(NOW);
        assertThatThrownBy(() -> notifications.save(second)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(notifications.findById(saved.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.CONFIRMADA);
    }

    @Test
    void savesAndReadsEmailDelivery() {
        Notification n = savedNotification();
        EmailDelivery d = EmailDelivery.create(UUID.randomUUID(), n.getId(), EmailType.CONFIRMACAO, NOW,
                UUID.randomUUID(), NOW);
        d.reserve(NOW, Duration.ofMinutes(2));
        d.markRetryPending("MailSendException", NOW);
        emails.save(d);

        EmailDelivery read = emails.findByNotificationIdAndType(n.getId(), EmailType.CONFIRMACAO).orElseThrow();
        assertThat(read.getStatus()).isEqualTo(EmailStatus.AGUARDANDO_RETRY);
        assertThat(read.getAttempts()).isEqualTo(1);
        assertThat(read.getLastError()).isEqualTo("MailSendException");
        assertThat(read.getSourceEventId()).isEqualTo(d.getSourceEventId());
        assertThat(emails.findByNotificationId(n.getId())).hasSize(1);
    }

    @Test
    void savesAndReadsSchedulingResponse() {
        Notification n = savedNotification();
        SchedulingResponse r = SchedulingResponse.create(UUID.randomUUID(), n.getId(), AppointmentStatus.CONFIRMADO, NOW);
        responses.save(r);
        r.reserve(NOW, Duration.ofMinutes(1));
        r.refuse("consulta já cancelada", NOW);
        responses.save(r);

        SchedulingResponse read = responses.findByNotificationId(n.getId()).orElseThrow();
        assertThat(read.getStatus()).isEqualTo(ResponseDeliveryStatus.RECUSADA);
        assertThat(read.getResponse()).isEqualTo(AppointmentStatus.CONFIRMADO);
        assertThat(read.getLastError()).isEqualTo("consulta já cancelada");
    }

    @Test
    void registersEachEventOnlyOnce() {
        UUID eventId = UUID.randomUUID();
        assertThat(processedEvents.register(eventId, UUID.randomUUID(), NOW)).isTrue();
        assertThat(processedEvents.register(eventId, UUID.randomUUID(), NOW)).isFalse();
    }

    @Test
    void transactionRunnerRollsBackEverythingOnFailure() {
        UUID eventId = UUID.randomUUID();
        assertThatThrownBy(() -> transactionRunner.runInTransaction(() -> {
            processedEvents.register(eventId, UUID.randomUUID(), NOW);
            throw new IllegalStateException("falha");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(processedEvents.register(eventId, UUID.randomUUID(), NOW)).isTrue();
    }
}
