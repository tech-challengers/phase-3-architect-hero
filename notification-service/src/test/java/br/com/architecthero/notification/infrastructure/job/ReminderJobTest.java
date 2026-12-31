package br.com.architecthero.notification.infrastructure.job;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.model.UuidGenerator;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** O job agendado dispara sozinho e envia o lembrete vencido (RF17, RF20). */
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "notification.jobs.enabled=true",
        "notification.reminders.initial-delay=PT0S",
        "notification.reminders.poll-interval=PT1S"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ReminderJobTest extends AbstractIntegrationTest {

    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;
    @Autowired ApplicationContext context;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    @Test
    void scheduledJobSendsADueReminderWithoutBeingCalled() {
        assertThat(context.getBeansOfType(ReminderJob.class)).hasSize(1);

        String recipient = "job-" + UUID.randomUUID() + "@example.test";
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(Duration.ofHours(20)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", recipient, "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr", now));
        EmailDelivery reminder = emails.save(EmailDelivery.create(UuidGenerator.generate(), n.getId(),
                EmailType.LEMBRETE, now.minusSeconds(1), UUID.randomUUID(), now));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(mailpit.messagesTo(recipient)).hasSize(1));
        assertThat(emails.findById(reminder.getId()).orElseThrow().getStatus()).isEqualTo(EmailStatus.ENVIADO);
    }
}
