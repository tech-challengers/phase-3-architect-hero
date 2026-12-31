package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.model.UuidGenerator;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryHeaders;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.infrastructure.job.ReminderDispatcher;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.ControllableSender;
import br.com.architecthero.notification.support.ControllableSenderConfig;
import br.com.architecthero.notification.support.KafkaListenersReady;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** T21: retry dos lembretes pelo tópico próprio, com falhas de envio controladas. */
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=true",
        "notification.retry.max-attempts=3",
        "notification.retry.initial-delay=300ms",
        "notification.retry.multiplier=2.0",
        "notification.retry.max-delay=1s"
})
@Import(ControllableSenderConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ReminderRetryFlowTest extends AbstractIntegrationTest {

    @Autowired ControllableSender sender;
    @Autowired ReminderDispatcher dispatcher;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;
    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaListenerEndpointRegistry registry;
    @Autowired KafkaAdmin kafkaAdmin;

    private KafkaConsumer<String, String> dlqConsumer;
    private final List<ConsumerRecord<String, String>> dlqRecords = new CopyOnWriteArrayList<>();

    @BeforeEach
    void setUp() {
        KafkaListenersReady.awaitAssigned(registry, kafkaAdmin);
        sender.reset();
        dlqConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "teste-dlq-lembrete-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        dlqConsumer.subscribe(List.of(KafkaTopics.NOTIFICATION_SCHEDULING_DLQ));
    }

    @AfterEach
    void tearDown() {
        dlqConsumer.close();
    }

    private Optional<ConsumerRecord<String, String>> dlqRecordFor(String key) {
        dlqConsumer.poll(Duration.ofMillis(300)).forEach(dlqRecords::add);
        return dlqRecords.stream().filter(r -> key.equals(r.key())).findFirst();
    }

    private record Seed(Notification notification, EmailDelivery reminder, String recipient) {
    }

    private Seed dueReminder() {
        String recipient = "lembrete-retry-" + UUID.randomUUID() + "@example.test";
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Notification n = notifications.save(Notification.create(UuidGenerator.generate(), UUID.randomUUID(),
                now.plus(Duration.ofHours(23)), AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", recipient, "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                now, "corr-lembrete", now));
        EmailDelivery reminder = emails.save(EmailDelivery.create(UuidGenerator.generate(), n.getId(),
                EmailType.LEMBRETE, now.minusSeconds(1), UUID.randomUUID(), now));
        return new Seed(n, reminder, recipient);
    }

    private EmailStatus statusOf(EmailDelivery reminder) {
        return emails.findById(reminder.getId()).orElseThrow().getStatus();
    }

    @Test
    void failedReminderIsRetriedThroughItsOwnTopicAndEventuallySent() {
        Seed seed = dueReminder();
        sender.failuresLeft.set(2);

        dispatcher.dispatchDue();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(sender.sentTo.get(seed.recipient())).isEqualTo(1));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(statusOf(seed.reminder())).isEqualTo(EmailStatus.ENVIADO));
        assertThat(emails.findById(seed.reminder().getId()).orElseThrow().getAttempts()).isEqualTo(2);
        assertThat(dlqRecordFor(seed.reminder().getId().toString())).isEmpty();
    }

    @Test
    void afterTheLimitTheReminderFailsAndGoesToTheDlq() {
        Seed seed = dueReminder();
        sender.failuresLeft.set(Integer.MAX_VALUE);
        String key = seed.reminder().getId().toString();

        dispatcher.dispatchDue();

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertThat(dlqRecordFor(key)).isPresent());
        ConsumerRecord<String, String> dlq = dlqRecordFor(key).orElseThrow();
        assertThat(dlq.value()).isEqualTo(key);
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.ORIGINAL_TOPIC))
                .isEqualTo(KafkaTopics.NOTIFICATION_REMINDER_RETRY);
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.RETRY_ATTEMPT)).isEqualTo("3");
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.CORRELATION_ID)).isEqualTo("corr-lembrete");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(statusOf(seed.reminder())).isEqualTo(EmailStatus.FALHOU));
        assertThat(sender.sentTo).doesNotContainKey(seed.recipient());
    }

    @Test
    void reminderIsNotSentWhenTheAppointmentStartsBeforeTheRetry() {
        Seed seed = dueReminder();
        sender.failuresLeft.set(1);
        // Quando o primeiro envio falha, a consulta passa a ter começado: o retry deve descartar o lembrete.
        sender.onFailure = () -> jdbc.update("UPDATE notification SET starts_at = now() - interval '1 minute' WHERE id = ?",
                seed.notification().getId());

        dispatcher.dispatchDue();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(statusOf(seed.reminder())).isEqualTo(EmailStatus.DESCARTADO));
        assertThat(sender.sentTo).doesNotContainKey(seed.recipient());
        assertThat(dlqRecordFor(seed.reminder().getId().toString())).isEmpty();
    }
}
