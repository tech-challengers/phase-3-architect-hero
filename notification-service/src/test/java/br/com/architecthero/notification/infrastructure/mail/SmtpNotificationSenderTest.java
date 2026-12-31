package br.com.architecthero.notification.infrastructure.mail;

import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.support.AbstractIntegrationTest;
import br.com.architecthero.notification.support.MailpitClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SmtpNotificationSenderTest extends AbstractIntegrationTest {

    @Autowired
    NotificationSenderPort sender;

    private final MailpitClient mailpit = new MailpitClient(mailpitApi());

    private NotificationMessage message(String recipient, String patientName, String beneficiaryName) {
        return message(EmailType.CONFIRMACAO, recipient, patientName, beneficiaryName,
                "http://localhost:8084/api/v1/notifications/abc?token=xyz");
    }

    private NotificationMessage message(EmailType type, String recipient, String patientName,
                                        String beneficiaryName, String link) {
        return new NotificationMessage(type, recipient, patientName, beneficiaryName,
                ZonedDateTime.of(2026, 3, 20, 10, 30, 0, 0, ZoneId.of("America/Sao_Paulo")),
                "Dra. Ana Souza", "Unidade Centro", "Rua das Flores, 100 - Centro, São Paulo/SP, CEP 01001000",
                "unidade@example.test", link);
    }

    private JsonNode sendAndFetch(NotificationMessage message) {
        sender.send(message);
        JsonNode summary = mailpit.messagesTo(message.recipient()).get(0);
        return mailpit.message(summary.path("ID").asString());
    }

    @Test
    void emailArrivesWithAllTheAppointmentData() {
        String recipient = "dados-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(recipient, "Maria Paciente", "Maria Paciente"));

        String html = mail.path("HTML").asString();
        String text = mail.path("Text").asString();
        for (String body : new String[]{html, text}) {
            assertThat(body).contains("Maria Paciente", "20/03/2026", "10:30", "Dra. Ana Souza",
                    "Unidade Centro", "Rua das Flores, 100", "http://localhost:8084/api/v1/notifications/abc?token=xyz");
        }
        assertThat(mail.path("To").get(0).path("Address").asString()).isEqualTo(recipient);
        assertThat(mail.path("From").path("Address").asString()).isEqualTo("no-reply@architecthero.com.br");
        assertThat(mail.path("Subject").asString()).isEqualTo("Confirme sua consulta");
    }

    @Test
    void emailNeverMentionsTheSpecialty() {
        String recipient = "sem-especialidade-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(recipient, "Maria Paciente", "Maria Paciente"));
        for (br.com.architecthero.commons.domain.enums.Specialty specialty
                : br.com.architecthero.commons.domain.enums.Specialty.values()) {
            assertThat(mail.path("HTML").asString().toLowerCase()).doesNotContain(specialty.name().toLowerCase());
        }
    }

    @Test
    void beneficiaryIsShownOnlyWhenDifferentFromThePatient() {
        String same = "mesmo-" + UUID.randomUUID() + "@example.test";
        assertThat(sendAndFetch(message(same, "Maria", "Maria")).path("HTML").asString())
                .doesNotContain("Consulta para");

        String other = "outro-" + UUID.randomUUID() + "@example.test";
        assertThat(sendAndFetch(message(other, "Maria", "João Filho")).path("HTML").asString())
                .contains("Consulta para", "João Filho");
    }

    @Test
    void namesContainingHtmlAreShownAsText() {
        String recipient = "html-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(recipient, "<script>alert(1)</script>", "<b>Negrito</b>"));

        String html = mail.path("HTML").asString();
        assertThat(html).doesNotContain("<script>").doesNotContain("<b>Negrito</b>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;").contains("&lt;b&gt;Negrito&lt;/b&gt;");
    }

    @Test
    void pendingReminderCarriesTheDataAndTheLinkToRespond() {
        String recipient = "lembrete-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.LEMBRETE, recipient, "Maria Paciente", "Maria Paciente",
                "http://localhost:8084/api/v1/notifications/abc?token=xyz"));

        assertThat(mail.path("Subject").asString()).isEqualTo("Lembrete da sua consulta");
        for (String body : new String[]{mail.path("HTML").asString(), mail.path("Text").asString()}) {
            assertThat(body).contains("Maria Paciente", "20/03/2026", "10:30", "Dra. Ana Souza", "Unidade Centro",
                    "http://localhost:8084/api/v1/notifications/abc?token=xyz");
        }
    }

    @Test
    void confirmedReminderCarriesTheUnitContactInsteadOfTheLink() {
        String recipient = "lembrete-confirmada-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.LEMBRETE, recipient, "Maria Paciente", "Maria Paciente", null));

        for (String body : new String[]{mail.path("HTML").asString(), mail.path("Text").asString()}) {
            assertThat(body).contains("unidade@example.test", "20/03/2026").doesNotContain("token=");
        }
    }

    @Test
    void reminderEscapesHtmlInNames() {
        String recipient = "lembrete-html-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.LEMBRETE, recipient, "<script>x</script>", "Maria", null));
        assertThat(mail.path("HTML").asString()).doesNotContain("<script>x</script>").contains("&lt;script&gt;");
    }

    @Test
    void confirmationWithoutLinkShowsTheUnitContactInstead() {
        String recipient = "confirmacao-sem-link-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.CONFIRMACAO, recipient, "Maria Paciente", "Maria Paciente", null));

        for (String body : new String[]{mail.path("HTML").asString(), mail.path("Text").asString()}) {
            assertThat(body).contains("unidade@example.test").doesNotContain("token=");
        }
    }

    @Test
    void cancellationEmailShowsTheCancelledAppointmentWithoutAnyLink() {
        String recipient = "cancelamento-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.CANCELAMENTO, recipient, "Maria Paciente", "Maria Paciente", null));

        assertThat(mail.path("Subject").asString()).isEqualTo("Consulta cancelada");
        for (String body : new String[]{mail.path("HTML").asString(), mail.path("Text").asString()}) {
            assertThat(body).contains("cancelada", "20/03/2026", "10:30", "Dra. Ana Souza", "Unidade Centro",
                    "unidade@example.test").doesNotContain("token=").doesNotContain("http://");
        }
    }

    @Test
    void cancellationEmailEscapesHtmlInNames() {
        String recipient = "cancelamento-html-" + UUID.randomUUID() + "@example.test";
        JsonNode mail = sendAndFetch(message(EmailType.CANCELAMENTO, recipient, "<img src=x>", "Maria", null));
        assertThat(mail.path("HTML").asString()).doesNotContain("<img src=x>").contains("&lt;img src=x&gt;");
    }
}
