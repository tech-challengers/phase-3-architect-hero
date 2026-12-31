package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.EventFixtures;
import br.com.architecthero.notification.support.KafkaListenersReady;
import br.com.architecthero.notification.support.MailpitClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/** Do Kafka ao e-mail: CA01 e CA02 de ponta a ponta. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AppointmentEventFlowTest extends AbstractIntegrationTest {

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired KafkaListenerEndpointRegistry registry;
    @Autowired KafkaAdmin kafkaAdmin;
    @Autowired JsonMapper json;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    @BeforeEach
    void waitForTheListeners() {
        KafkaListenersReady.awaitAssigned(registry, kafkaAdmin);
    }

    private EventEnvelope<AppointmentEventPayload> eventFor(UUID appointmentId, String email, Duration fromNow) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.now().plus(fromNow), ZoneId.of("America/Sao_Paulo"));
        return EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, Instant.now(),
                EventFixtures.payload(appointmentId, dateTime, AppointmentStatus.AGENDADO, email));
    }

    private void publish(EventEnvelope<AppointmentEventPayload> envelope) {
        kafka.send(KafkaTopics.SCHEDULING_EVENTS, envelope.aggregateId(), json.writeValueAsString(envelope)).join();
    }

    @Test
    void ca01_createdEventSendsTheConfirmationEmailAndKeepsStatusPending() {
        UUID appointmentId = UUID.randomUUID();
        String email = "ca01-" + UUID.randomUUID() + "@example.test";

        publish(eventFor(appointmentId, email, Duration.ofDays(3)));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(mailpit.messagesTo(email)).hasSize(1));

        Notification n = notifications.findByAppointmentId(appointmentId).orElseThrow();
        assertThat(n.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);
        EmailDelivery confirmation = emails.findByNotificationIdAndType(n.getId(), EmailType.CONFIRMACAO).orElseThrow();
        assertThat(confirmation.getStatus()).isEqualTo(EmailStatus.ENVIADO);
        assertThat(emails.findByNotificationIdAndType(n.getId(), EmailType.LEMBRETE).orElseThrow().getStatus())
                .isEqualTo(EmailStatus.PENDENTE);
    }

    @Test
    void ca02_repeatedEventDoesNotSendASecondEmail() throws Exception {
        UUID appointmentId = UUID.randomUUID();
        String email = "ca02-" + UUID.randomUUID() + "@example.test";
        EventEnvelope<AppointmentEventPayload> event = eventFor(appointmentId, email, Duration.ofDays(3));

        publish(event);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(mailpit.messagesTo(email)).hasSize(1));

        publish(event);
        // Um evento sentinela posterior garante que o repetido já foi consumido (mesma partição).
        String sentinelEmail = "ca02-sentinela-" + UUID.randomUUID() + "@example.test";
        publish(sameKeyEvent(appointmentId, sentinelEmail));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(notifications.findByAppointmentId(appointmentId).orElseThrow().getDetails().patientEmail())
                        .isEqualTo(sentinelEmail));

        assertThat(mailpit.messagesTo(email)).hasSize(1);
    }

    /** Atualização posterior da mesma consulta, na mesma chave (partição), para servir de marcador. */
    private EventEnvelope<AppointmentEventPayload> sameKeyEvent(UUID appointmentId, String email) {
        LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(3)), ZoneId.of("America/Sao_Paulo"));
        return EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, Instant.now().plusSeconds(5),
                EventFixtures.payload(appointmentId, dateTime, AppointmentStatus.AGENDADO, email));
    }
}
