package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.AddressPayload;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.messaging.event.ExamResultPayload;
import br.com.architecthero.notification.application.usecase.DeliverResponsesUseCase;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.infrastructure.job.ReminderDispatcher;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.KafkaListenersReady;
import br.com.architecthero.notification.support.LogCapture;
import br.com.architecthero.notification.support.MailpitClient;
import ch.qos.logback.classic.spi.ILoggingEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Privacidade e rastreabilidade de uma execução completa: evento, e-mail, página, resposta, entrega ao Scheduling,
 * lembrete, evento inválido, mensagem ilegível e cancelamento. Dados pessoais, resultados de exames e tokens não
 * podem aparecer em logs; exames não podem ser guardados; e o correlationId deve acompanhar as linhas de log.
 */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PrivacyFlowTest extends AbstractIntegrationTest {

    private static final String EXAM_MARKER = "RESULTADO-SIGILOSO-DO-EXAME-7731";
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    @Autowired MockMvc mvc;
    @Autowired NotificationRepositoryPort notifications;
    @Autowired DeliverResponsesUseCase deliverResponses;
    @Autowired ReminderDispatcher reminders;
    @Autowired JdbcTemplate jdbc;
    @Autowired KafkaListenerEndpointRegistry registry;
    @Autowired KafkaAdmin kafkaAdmin;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    private static LocalDateTime inDays(int days) {
        return LocalDateTime.ofInstant(Instant.now().plus(Duration.ofDays(days)), ZoneId.of("America/Sao_Paulo"));
    }

    private AppointmentEventPayload payload(UUID appointmentId, String email, String name, AppointmentStatus status) {
        return new AppointmentEventPayload(appointmentId, inDays(3), status,
                UUID.randomUUID(), "Doutora Sigilosa Privacidade", Specialty.values()[0],
                UUID.randomUUID(), "Unidade Sigilosa Privacidade", "contato-unidade-privacidade@example.test",
                new AddressPayload("Rua Sigilosa Privacidade", "999", null, "Bairro Sigiloso", "São Paulo",
                        BrazilianState.SP, "01001000"),
                UUID.randomUUID(), name, email, "11955554444", "Beltrano Sigiloso Privacidade",
                List.of(new ExamResultPayload("Exame sigiloso", EXAM_MARKER, LocalDateTime.now(), "obs " + EXAM_MARKER)),
                EventOperation.CREATED);
    }

    private EventEnvelope<AppointmentEventPayload> envelope(String type, String correlationId, AppointmentEventPayload payload) {
        EventOperation operation = EventTypes.APPOINTMENT_DELETED.equals(type) ? EventOperation.DELETED : EventOperation.CREATED;
        return new EventEnvelope<>(UUID.randomUUID(), type, br.com.architecthero.commons.domain.enums.AggregateType.APPOINTMENT,
                payload.appointmentId().toString(), operation, Instant.now(), correlationId,
                EventEnvelope.CURRENT_SCHEMA_VERSION, payload);
    }

    private void publish(String key, String message) {
        kafka.send(KafkaTopics.SCHEDULING_EVENTS, key, message).join();
    }

    private List<JsonNode> mailsTo(String email) {
        return mailpit.messagesTo(email);
    }

    @Test
    void aCompleteRunNeverLeaksPersonalDataExamResultsOrTokensAndCarriesTheCorrelationId() throws Exception {
        KafkaListenersReady.awaitAssigned(registry, kafkaAdmin);
        String email = "privacidade-" + UUID.randomUUID() + "@example.test";
        String name = "Fulana Sigilosa Privacidade";
        String correlation = "corr-privacidade-" + UUID.randomUUID();
        String invalidCorrelation = "corr-invalido-" + UUID.randomUUID();
        UUID appointmentId = UUID.randomUUID();

        try (LogCapture logs = new LogCapture()) {
            // 1. Criação: e-mail de confirmação com o link.
            publish(appointmentId.toString(), json.writeValueAsString(
                    envelope(EventTypes.APPOINTMENT_CREATED, correlation, payload(appointmentId, email, name, AppointmentStatus.AGENDADO))));
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(mailsTo(email)).hasSize(1));
            JsonNode confirmation = mailpit.message(mailsTo(email).get(0).path("ID").asString());
            Matcher matcher = TOKEN.matcher(confirmation.path("HTML").asString());
            assertThat(matcher.find()).isTrue();
            String token = matcher.group(1);
            Notification notification = notifications.findByAppointmentId(appointmentId).orElseThrow();

            // 2. O paciente abre o link, confirma, e a resposta segue ao Scheduling.
            mvc.perform(get("/api/v1/notifications/" + notification.getId()).param("token", token)).andExpect(status().isOk());
            mvc.perform(get("/api/v1/notifications/" + notification.getId()).param("token", "token-invalido-xyz"))
                    .andExpect(status().isNotFound());
            mvc.perform(post("/api/v1/notifications/" + notification.getId() + "/confirm").param("token", token))
                    .andExpect(status().isOk());
            mvc.perform(post("/api/v1/notifications/" + notification.getId() + "/abort").param("token", token))
                    .andExpect(status().isConflict());
            deliverResponses.execute(50);

            // 3. Lembrete vencido.
            jdbc.update("UPDATE email_delivery SET due_at = now() - interval '1 second' WHERE notification_id = ? AND type = 'LEMBRETE'",
                    notification.getId());
            reminders.dispatchDue();
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(mailsTo(email)).hasSize(2));

            // 4. Evento inválido (sem e-mail) e mensagem ilegível que contém dados pessoais.
            UUID invalidAppointment = UUID.randomUUID();
            publish(invalidAppointment.toString(), json.writeValueAsString(
                    envelope(EventTypes.APPOINTMENT_CREATED, invalidCorrelation,
                            payload(invalidAppointment, null, name, AppointmentStatus.AGENDADO))));
            publish("ilegivel-" + UUID.randomUUID(), "isto nao e json: " + email + " " + name);

            // 5. Cancelamento: o paciente recebe o aviso.
            publish(appointmentId.toString(), json.writeValueAsString(
                    envelope(EventTypes.APPOINTMENT_DELETED, correlation, payload(appointmentId, email, name, AppointmentStatus.AGENDADO))));
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(mailsTo(email)).hasSize(3));

            // Um evento válido depois dos inválidos garante que a fila seguiu.
            String lastEmail = "privacidade-ultimo-" + UUID.randomUUID() + "@example.test";
            UUID lastAppointment = UUID.randomUUID();
            publish(lastAppointment.toString(), json.writeValueAsString(
                    envelope(EventTypes.APPOINTMENT_CREATED, "corr-ultimo", payload(lastAppointment, lastEmail, name, AppointmentStatus.AGENDADO))));
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(mailsTo(lastEmail)).hasSize(1));

            // ---- RNF03: nada de dados pessoais, exames ou tokens nos logs ----
            String everything = logs.fullText();
            assertThat(everything).isNotBlank();
            for (String secret : List.of(email, lastEmail, name, "Beltrano Sigiloso", "Doutora Sigilosa",
                    "Rua Sigilosa", "Bairro Sigiloso", "01001000", "11955554444",
                    "contato-unidade-privacidade", EXAM_MARKER, token, "token=")) {
                assertThat(everything).as("os logs não devem conter '%s'", secret).doesNotContain(secret);
            }

            // ---- RNF04: o correlationId acompanha as linhas escritas durante o tratamento do evento ----
            List<ILoggingEvent> withCorrelation = logs.events().stream()
                    .filter(e -> invalidCorrelation.equals(e.getMDCPropertyMap().get("correlationId"))).toList();
            assertThat(withCorrelation).as("linhas de log do evento inválido com o correlationId").isNotEmpty();
            // Também no caminho feliz: o evento de criação deixa uma linha com o seu correlationId.
            assertThat(logs.events().stream()
                    .filter(e -> correlation.equals(e.getMDCPropertyMap().get("correlationId"))).toList())
                    .as("linhas de log do evento válido com o correlationId").isNotEmpty();
        }

        // ---- RNF03: resultados de exames não são guardados em nenhuma tabela, nem enviados por e-mail ----
        for (String table : List.of("notification", "email_delivery", "scheduling_response", "processed_event")) {
            List<String> rows = jdbc.queryForList("SELECT row_to_json(t)::text FROM " + table + " t", String.class);
            assertThat(String.join("\n", rows)).as("tabela %s", table).doesNotContain(EXAM_MARKER);
        }
        for (JsonNode summary : mailsTo(email)) {
            JsonNode mail = mailpit.message(summary.path("ID").asString());
            assertThat(mail.path("HTML").asString()).doesNotContain(EXAM_MARKER).doesNotContain("11955554444");
            assertThat(mail.path("Text").asString()).doesNotContain(EXAM_MARKER).doesNotContain("11955554444");
        }
    }
}
