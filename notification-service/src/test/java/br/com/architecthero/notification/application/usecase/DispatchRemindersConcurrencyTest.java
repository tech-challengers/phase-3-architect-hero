package br.com.architecthero.notification.application.usecase;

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

/** CA11: exatamente um lembrete, mesmo com várias instâncias executando ao mesmo tempo. */
class DispatchRemindersConcurrencyTest extends AbstractIntegrationTest {

    @Autowired DispatchRemindersUseCase dispatchReminders;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    private EmailDelivery dueReminder(String recipient) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(Duration.ofHours(23)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", recipient, "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr", now));
        return emails.save(EmailDelivery.create(UuidGenerator.generate(), n.getId(), EmailType.LEMBRETE,
                now.minusSeconds(1), UUID.randomUUID(), now));
    }

    @Test
    void ca11_simultaneousExecutionsSendASingleReminder() throws Exception {
        String recipient = "ca11-" + UUID.randomUUID() + "@example.test";
        EmailDelivery reminder = dueReminder(recipient);

        int instances = 6;
        ExecutorService pool = Executors.newFixedThreadPool(instances);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < instances; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return dispatchReminders.execute(50).processed();
            }));
        }
        start.countDown();
        for (Future<Integer> future : futures) {
            future.get();
        }
        pool.shutdown();

        assertThat(mailpit.messagesTo(recipient)).hasSize(1);
        assertThat(emails.findById(reminder.getId()).orElseThrow().getStatus()).isEqualTo(EmailStatus.ENVIADO);
    }

    @Test
    void reminderThatIsNotDueYetIsLeftAlone() {
        String recipient = "futuro-" + UUID.randomUUID() + "@example.test";
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(Duration.ofDays(3)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", recipient, "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr", now));
        EmailDelivery reminder = emails.save(EmailDelivery.create(UuidGenerator.generate(), n.getId(),
                EmailType.LEMBRETE, now.plus(Duration.ofDays(2)), UUID.randomUUID(), now));

        dispatchReminders.execute(50);

        assertThat(mailpit.messagesTo(recipient)).isEmpty();
        assertThat(emails.findById(reminder.getId()).orElseThrow().getStatus()).isEqualTo(EmailStatus.PENDENTE);
    }
}
