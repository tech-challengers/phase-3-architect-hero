package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.notification.application.model.ResponseAction;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.application.usecase.RespondNotificationUseCase;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import br.com.architecthero.notification.domain.enums.EmailStatus;
import br.com.architecthero.notification.domain.enums.EmailType;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** CA08 e CA19 de ponta a ponta: do Kafka ao e-mail, com a resposta do paciente no meio. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CancellationFlowTest extends AbstractIntegrationTest {

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired EmailDeliveryRepositoryPort emails;
    @Autowired RespondNotificationUseCase respond;
    @Autowired ResponseTokenPort tokens;
    @Autowired MockMvc mvc;
    @Autowired KafkaListenerEndpointRegistry registry;
    @Autowired KafkaAdmin kafkaAdmin;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    @BeforeEach
    void waitForTheListeners() {
        KafkaListenersReady.awaitAssigned(registry, kafkaAdmin);
    }

    private static LocalDateTime inDays(int days) {
        return LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(days)), ZoneId.of("America/Sao_Paulo"));
    }

    private void publish(EventEnvelope<AppointmentEventPayload> envelope) {
        kafka.send(KafkaTopics.SCHEDULING_EVENTS, envelope.aggregateId(), json.writeValueAsString(envelope)).join();
    }

    private List<String> subjectsTo(String recipient) {
        return mailpit.messagesTo(recipient).stream().map(m -> m.path("Subject").asString()).toList();
    }

    private Notification awaitNotification(UUID appointmentId) {
        await().atMost(Duration.ofSeconds(30)).until(() -> notifications.findByAppointmentId(appointmentId).isPresent());
        return notifications.findByAppointmentId(appointmentId).orElseThrow();
    }

    @Test
    void ca08_confirmedAppointmentThatIsRescheduledSendsTheCancellationAndTheNewConfirmation() throws Exception {
        String email = "ca08-" + UUID.randomUUID() + "@example.test";
        UUID original = UUID.randomUUID();
        UUID rescheduled = UUID.randomUUID();

        publish(EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, Instant.now(),
                EventFixtures.payload(original, inDays(3), AppointmentStatus.AGENDADO, email)));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(subjectsTo(email)).containsExactly("Confirme sua consulta"));

        Notification originalNotification = awaitNotification(original);
        String token = tokens.generate(originalNotification.getId());
        respond.execute(new RespondNotificationUseCase.Command(originalNotification.getId(), token, ResponseAction.CONFIRM));
        assertThat(notifications.findById(originalNotification.getId()).orElseThrow().getConfirmationStatus())
                .isEqualTo(ConfirmationStatus.CONFIRMADA);

        // Remarcar: cancela a consulta original e cria outra, com novo ID, em eventos de chaves diferentes.
        publish(EventFixtures.envelope(EventTypes.APPOINTMENT_DELETED, Instant.now(),
                EventFixtures.payload(original, inDays(3), AppointmentStatus.AGENDADO, email)));
        publish(EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, Instant.now(),
                EventFixtures.payload(rescheduled, inDays(5), AppointmentStatus.AGENDADO, email)));

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() ->
                assertThat(subjectsTo(email)).containsExactlyInAnyOrder(
                        "Confirme sua consulta", "Consulta cancelada", "Confirme sua consulta"));

        Notification after = notifications.findById(originalNotification.getId()).orElseThrow();
        assertThat(after.getConfirmationStatus()).isEqualTo(ConfirmationStatus.ABORTADA);
        assertThat(after.getAbortedBy()).isEqualTo(AbortedBy.SCHEDULING);
        assertThat(emails.findByNotificationIdAndType(after.getId(), EmailType.LEMBRETE).orElseThrow().getStatus())
                .isEqualTo(EmailStatus.DESCARTADO);
        assertThat(emails.findByNotificationIdAndType(after.getId(), EmailType.CANCELAMENTO).orElseThrow().getStatus())
                .isEqualTo(EmailStatus.ENVIADO);

        Notification newNotification = awaitNotification(rescheduled);
        assertThat(newNotification.getConfirmationStatus()).isEqualTo(ConfirmationStatus.PENDENTE);

        // O link da consulta original passa a ser recusado.
        mvc.perform(get("/api/v1/notifications/" + after.getId()).param("token", token))
                .andExpect(status().isConflict());
    }

    @Test
    void ca19_cancellationAfterThePatientAbortedSendsNoCancellationEmail() throws Exception {
        String email = "ca19-" + UUID.randomUUID() + "@example.test";
        UUID appointmentId = UUID.randomUUID();

        publish(EventFixtures.envelope(EventTypes.APPOINTMENT_CREATED, Instant.now(),
                EventFixtures.payload(appointmentId, inDays(3), AppointmentStatus.AGENDADO, email)));
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(subjectsTo(email)).hasSize(1));
        Notification n = awaitNotification(appointmentId);
        respond.execute(new RespondNotificationUseCase.Command(n.getId(), tokens.generate(n.getId()), ResponseAction.ABORT));

        publish(EventFixtures.envelope(EventTypes.APPOINTMENT_UPDATED, Instant.now(),
                EventFixtures.payload(appointmentId, inDays(3), AppointmentStatus.CANCELADO, email)));

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(notifications.findById(n.getId()).orElseThrow().getAppointmentStatus())
                        .isEqualTo(AppointmentStatus.CANCELADO));
        assertThat(notifications.findById(n.getId()).orElseThrow().getAbortedBy()).isEqualTo(AbortedBy.PACIENTE);
        assertThat(emails.findByNotificationIdAndType(n.getId(), EmailType.CANCELAMENTO)).isEmpty();
        assertThat(subjectsTo(email)).containsExactly("Confirme sua consulta");
    }
}
