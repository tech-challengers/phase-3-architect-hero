package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.application.usecase.ProcessAppointmentEventUseCase;
import br.com.architecthero.notification.application.usecase.SendEmailUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Consome os eventos de agendamento. A leitura só é confirmada depois de os e-mails do evento terem sido
 * enviados; se algum falhar, a leitura volta a ser entregue e o evento já processado só retoma o envio.
 */
@Component
public class AppointmentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(AppointmentEventConsumer.class);
    private static final Duration REDELIVERY_DELAY = Duration.ofSeconds(5);

    private final EventEnvelopeReader reader;
    private final ProcessAppointmentEventUseCase processEvent;
    private final SendEmailUseCase sendEmail;

    public AppointmentEventConsumer(
            EventEnvelopeReader reader,
            ProcessAppointmentEventUseCase processEvent,
            SendEmailUseCase sendEmail
    ) {
        this.reader = reader;
        this.processEvent = processEvent;
        this.sendEmail = sendEmail;
    }

    @KafkaListener(
            topics = KafkaTopics.SCHEDULING_EVENTS,
            groupId = KafkaTopics.NOTIFICATION_CONSUMER_GROUP)
    public void onMessage(String message, Acknowledgment acknowledgment) {
        EventEnvelope<AppointmentEventPayload> envelope = reader.read(message);
        if (envelope.aggregateType() != AggregateType.APPOINTMENT) {
            acknowledgment.acknowledge();
            return;
        }

        MDC.put("correlationId", String.valueOf(envelope.correlationId()));
        try {
            List<UUID> emailIds = processEvent.execute(envelope);
            boolean failed = false;
            for (UUID emailId : emailIds) {
                SendEmailResult result = sendEmail.execute(emailId);
                if (result.isFailure()) {
                    failed = true;
                    log.warn("Falha ao enviar e-mail do evento {}: {}", envelope.eventId(), result.error());
                }
            }
            if (failed) {
                acknowledgment.nack(REDELIVERY_DELAY);
                return;
            }
            acknowledgment.acknowledge();
        } finally {
            MDC.remove("correlationId");
        }
    }
}
