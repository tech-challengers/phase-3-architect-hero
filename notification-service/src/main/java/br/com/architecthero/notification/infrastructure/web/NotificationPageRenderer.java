package br.com.architecthero.notification.infrastructure.web;

import br.com.architecthero.notification.application.model.NotificationView;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Monta a página HTML de resposta. O Thymeleaf escapa todos os dados do paciente. */
@Component
public class NotificationPageRenderer {

    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", PT_BR);

    private final ITemplateEngine templateEngine;

    public NotificationPageRenderer(ITemplateEngine templateEngine) {
        this.templateEngine = templateEngine;
    }

    public String render(NotificationView view, String token) {
        Context context = new Context(PT_BR);
        context.setVariable("view", view);
        context.setVariable("state", view.state().name());
        context.setVariable("token", token);
        context.setVariable("date", DATE.format(view.appointmentDateTime()));
        context.setVariable("time", TIME.format(view.appointmentDateTime()));
        return templateEngine.process("notification/response", context);
    }

    public String renderNotFound() {
        return templateEngine.process("notification/not-found", new Context(PT_BR));
    }
}
