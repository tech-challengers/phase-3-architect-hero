package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryHeaders;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.EventFixtures;
import br.com.architecthero.notification.support.KafkaListenersReady;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** CA13 e CA14: retry, DLQ e evento inválido sem travar a fila, com falhas de envio controladas. */
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=true",
        "notification.retry.max-attempts=3",
        "notification.retry.initial-delay=300ms",
        "notification.retry.multiplier=2.0",
        "notification.retry.max-delay=1s"
})
@Import(RetryFlowTest.ControllableSenderConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RetryFlowTest extends AbstractIntegrationTest {

    /** Remetente que falha um número controlado de vezes e registra o que enviou. */
    static class ControllableSender implements NotificationSenderPort {
        final AtomicInteger failuresLeft = new AtomicInteger();
        final Map<String, Integer> sentTo = new ConcurrentHashMap<>();

        @Override
        public void send(NotificationMessage message) {
            if (failuresLeft.get() > 0) {
                failuresLeft.decrementAndGet();
                throw new IllegalStateException("SMTP fora do ar para " + message.recipient());
            }
            sentTo.merge(message.recipient(), 1, Integer::sum);
        }
    }

    @TestConfiguration
    static class ControllableSenderConfig {
        @Bean
        @Primary
        ControllableSender controllableSender() {
            return new ControllableSender();
        }
    }

    @Autowired ControllableSender sender;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired KafkaListenerEndpointRegistry registry;
    @Autowired KafkaAdmin kafkaAdmin;
    @Autowired JsonMapper json;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;

    private KafkaConsumer<String, String> dlqConsumer;
    private final List<ConsumerRecord<String, String>> dlqRecords = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startDlqConsumer() {
        KafkaListenersReady.awaitAssigned(registry, kafkaAdmin);
        sender.failuresLeft.set(0);
        dlqConsumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "teste-dlq-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        dlqConsumer.subscribe(List.of(KafkaTopics.NOTIFICATION_SCHEDULING_DLQ));
    }

    @AfterEach
    void closeDlqConsumer() {
        dlqConsumer.close();
    }

    private Optional<ConsumerRecord<String, String>> dlqRecordFor(String key) {
        dlqConsumer.poll(Duration.ofMillis(300)).forEach(dlqRecords::add);
        return dlqRecords.stream().filter(r -> key.equals(r.key())).findFirst();
    }

    private EventEnvelope<AppointmentEventPayload> created(UUID appointmentId, String email) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(3)),
                ZoneId.of("America/Sao_Paulo"));
        return EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, Instant.now(),
                EventFixtures.payload(appointmentId, dateTime, AppointmentStatus.AGENDADO, email));
    }

    private void publish(String key, String value) {
        kafka.send(KafkaTopics.SCHEDULING_EVENTS, key, value).join();
    }

    private void publish(EventEnvelope<AppointmentEventPayload> envelope) {
        publish(envelope.aggregateId(), json.writeValueAsString(envelope));
    }

    private EmailDelivery confirmationOf(UUID appointmentId) {
        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        return emails.findByNotificationIdAndType(n.getId(), EmailType.CONFIRMACAO).orElseThrow();
    }

    @Test
    void ca13_failedSendIsRetriedWithTheSameEventAndEventuallySent() {
        UUID appointmentId = UUID.randomUUID();
        String email = "retry-" + UUID.randomUUID() + "@example.test";
        sender.failuresLeft.set(2);

        publish(created(appointmentId, email));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(sender.sentTo.get(email)).isEqualTo(1));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(confirmationOf(appointmentId).getStatus()).isEqualTo(EmailStatus.ENVIADO));
        assertThat(confirmationOf(appointmentId).getAttempts()).isEqualTo(2);
        assertThat(dlqRecordFor(appointmentId.toString())).isEmpty();
    }

    @Test
    void ca13_afterTheLimitTheMessageGoesToTheDlqAndTheEmailFails() {
        UUID appointmentId = UUID.randomUUID();
        String email = "limite-" + UUID.randomUUID() + "@example.test";
        sender.failuresLeft.set(Integer.MAX_VALUE);

        publish(created(appointmentId, email));

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertThat(dlqRecordFor(appointmentId.toString())).isPresent());
        ConsumerRecord<String, String> dlq = dlqRecordFor(appointmentId.toString()).orElseThrow();
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.RETRY_ATTEMPT)).isEqualTo("3");
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.MAX_RETRIES)).isEqualTo("3");
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.ORIGINAL_TOPIC))
                .isEqualTo(KafkaTopics.SCHEDULING_EVENTS);
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.ERROR_REASON)).isEqualTo("IllegalStateException");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(confirmationOf(appointmentId).getStatus()).isEqualTo(EmailStatus.FALHOU));
        assertThat(confirmationOf(appointmentId).getAttempts()).isEqualTo(3);
        assertThat(sender.sentTo).doesNotContainKey(email);
    }

    @Test
    void noHeaderOfTheDlqMessageContainsPersonalData() {
        UUID appointmentId = UUID.randomUUID();
        String email = "pii-" + UUID.randomUUID() + "@example.test";
        sender.failuresLeft.set(Integer.MAX_VALUE);

        publish(created(appointmentId, email));

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertThat(dlqRecordFor(appointmentId.toString())).isPresent());
        ConsumerRecord<String, String> dlq = dlqRecordFor(appointmentId.toString()).orElseThrow();
        List<String> values = new ArrayList<>();
        for (Header header : dlq.headers()) {
            values.add(new String(header.value(), StandardCharsets.UTF_8));
        }
        assertThat(values).isNotEmpty();
        assertThat(String.join("|", values))
                .doesNotContain("@")
                .doesNotContain("Maria Paciente")
                .doesNotContain(email);
    }

    @Test
    void ca14_eventWithoutPatientEmailGoesStraightToTheDlqAndTheQueueKeepsMoving() {
        UUID invalidAppointment = UUID.randomUUID();
        UUID validAppointment = UUID.randomUUID();
        String email = "depois-" + UUID.randomUUID() + "@example.test";

        publish(created(invalidAppointment, null));
        publish(created(validAppointment, email));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(dlqRecordFor(invalidAppointment.toString())).isPresent());
        ConsumerRecord<String, String> dlq = dlqRecordFor(invalidAppointment.toString()).orElseThrow();
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.ERROR_REASON)).isEqualTo("INVALID_APPOINTMENT_EVENT");
        assertThat(RetryPublisher.headerValue(dlq, RetryHeaders.RETRY_ATTEMPT)).isEqualTo("1");

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(sender.sentTo.get(email)).isEqualTo(1));
        assertThat(notifications.findByAppointmentId(invalidAppointment)).isEmpty();
    }

    @Test
    void unreadableMessageGoesToTheDlqWithoutBlockingTheQueue() {
        String key = "ilegivel-" + UUID.randomUUID();
        UUID validAppointment = UUID.randomUUID();
        String email = "apos-ilegivel-" + UUID.randomUUID() + "@example.test";

        publish(key, "isto não é um evento");
        publish(created(validAppointment, email));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(dlqRecordFor(key)).isPresent());
        assertThat(RetryPublisher.headerValue(dlqRecordFor(key).orElseThrow(), RetryHeaders.ERROR_REASON))
                .isEqualTo("InvalidEventException");
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(sender.sentTo.get(email)).isEqualTo(1));
    }
}
