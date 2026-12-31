package br.com.architecthero.notification.infrastructure.mail;

import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Envio por SMTP. Os templates Thymeleaf escapam os dados, então nomes com HTML aparecem como texto. */
public class SmtpNotificationSender implements NotificationSenderPort {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", PT_BR);

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final String from;

    public SmtpNotificationSender(JavaMailSender mailSender, TemplateEngine templateEngine, String from) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.from = from;
    }

    @Override
    public void send(NotificationMessage message) {
        String template;
        String subject;
        switch (message.type()) {
            case CONFIRMACAO -> {
                template = "confirmation";
                subject = "Confirme sua consulta";
            }
            case LEMBRETE -> {
                template = "reminder";
                subject = "Lembrete da sua consulta";
            }
            default -> throw new UnsupportedOperationException(
                    "Tipo de e-mail ainda não suportado: " + message.type());
        }
        Context context = new Context(PT_BR);
        context.setVariable("patientName", message.patientName());
        boolean forSomeoneElse = message.beneficiaryName() != null && !message.beneficiaryName().isBlank()
                && !message.beneficiaryName().equals(message.patientName());
        context.setVariable("beneficiaryName", forSomeoneElse ? message.beneficiaryName() : null);
        context.setVariable("date", DATE.format(message.appointmentDateTime()));
        context.setVariable("time", TIME.format(message.appointmentDateTime()));
        context.setVariable("doctorName", message.doctorName());
        context.setVariable("unitName", message.unitName());
        context.setVariable("unitAddress", message.unitAddress());
        context.setVariable("responseLink", message.responseLink());
        context.setVariable("unitContactEmail", message.unitContactEmail());

        String html = templateEngine.process(template + ".html", context);
        String text = templateEngine.process(template + ".txt", context);
        try {
            MimeMessage mime = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mime, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(message.recipient());
            helper.setSubject(subject);
            helper.setText(text, html);
            mailSender.send(mime);
        } catch (MessagingException ex) {
            throw new IllegalStateException("Falha ao montar o e-mail.", ex);
        }
    }
}
