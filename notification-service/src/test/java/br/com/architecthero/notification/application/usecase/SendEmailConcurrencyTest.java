package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.MailpitClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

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

class SendEmailConcurrencyTest extends AbstractIntegrationTest {

    @Autowired SendEmailUseCase sendEmail;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;
    @Autowired JdbcTemplate jdbc;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    private EmailDelivery pendingEmail(String recipient) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(),
                now.plus(Duration.ofDays(3)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", recipient, "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr", now));
        return emails.save(EmailDelivery.create(UUID.randomUUID(), n.getId(), EmailType.CONFIRMACAO,
                now.minusSeconds(1), UUID.randomUUID(), now));
    }

    @Test
    void simultaneousSendsOfTheSameEmailProduceASingleMessage() throws Exception {
        String recipient = "concorrencia-" + UUID.randomUUID() + "@example.test";
        EmailDelivery delivery = pendingEmail(recipient);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<SendEmailResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return sendEmail.execute(delivery.getId());
            }));
        }
        start.countDown();
        List<SendEmailResult> results = new ArrayList<>();
        for (Future<SendEmailResult> future : futures) {
            results.add(future.get());
        }
        pool.shutdown();

        assertThat(results).filteredOn(r -> r.outcome() == SendEmailResult.Outcome.SENT).hasSize(1);
        assertThat(results).filteredOn(r -> r.outcome() == SendEmailResult.Outcome.SKIPPED).hasSize(threads - 1);
        assertThat(mailpit.messagesTo(recipient)).hasSize(1);
        assertThat(emails.findById(delivery.getId()).orElseThrow().getStatus()).isEqualTo(EmailStatus.ENVIADO);
    }

    @Test
    void expiredLeaseIsResumedButAnActiveOneIsRespected() {
        String recipient = "reserva-" + UUID.randomUUID() + "@example.test";
        EmailDelivery delivery = pendingEmail(recipient);

        jdbc.update("UPDATE email_delivery SET status = 'ENVIANDO', lease_until = now() + interval '1 minute' WHERE id = ?",
                delivery.getId());
        assertThat(sendEmail.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SKIPPED);
        assertThat(mailpit.messagesTo(recipient)).isEmpty();

        jdbc.update("UPDATE email_delivery SET lease_until = now() - interval '1 second' WHERE id = ?", delivery.getId());
        assertThat(sendEmail.execute(delivery.getId()).outcome()).isEqualTo(SendEmailResult.Outcome.SENT);
        assertThat(mailpit.messagesTo(recipient)).hasSize(1);
    }
}
