package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.application.usecase.ProcessAppointmentEventUseCase;
import br.com.architecthero.notification.application.usecase.SendEmailUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Trata um evento já lido: registra, envia os e-mails e classifica o resultado. Serve tanto ao consumer
 * principal quanto ao de retry, porque uma mensagem de retry traz o mesmo {@code eventId}.
 */
@Component
public class AppointmentEventHandler {

    private static final Logger log = LoggerFactory.getLogger(AppointmentEventHandler.class);

    private final ProcessAppointmentEventUseCase processEvent;
    private final SendEmailUseCase sendEmail;

    public AppointmentEventHandler(ProcessAppointmentEventUseCase processEvent, SendEmailUseCase sendEmail) {
        this.processEvent = processEvent;
        this.sendEmail = sendEmail;
    }

    public HandlingResult handle(EventEnvelope<AppointmentEventPayload> envelope) {
        MDC.put("correlationId", String.valueOf(envelope.correlationId()));
        try {
            List<UUID> emailIds = processEvent.execute(envelope);
            String error = null;
            for (UUID emailId : emailIds) {
                SendEmailResult result = sendEmail.execute(emailId);
                if (result.isFailure()) {
                    error = result.error();
                }
            }
            if (error != null) {
                log.warn("Falha ao enviar e-mail do evento {}: {}", envelope.eventId(), error);
                return HandlingResult.temporary(error);
            }
            log.info("Evento {} tratado: {} e-mail(s) a enviar", envelope.eventId(), emailIds.size());
            return HandlingResult.ok();
        } catch (ValidationException ex) {
            log.warn("Evento {} inválido: {}", envelope.eventId(), ex.getCode());
            return HandlingResult.permanent(ex.getCode());
        } catch (RuntimeException ex) {
            log.warn("Falha temporária ao tratar o evento {}: {}", envelope.eventId(), ex.getClass().getSimpleName());
            return HandlingResult.temporary(ex.getClass().getSimpleName());
        } finally {
            MDC.remove("correlationId");
        }
    }
}
