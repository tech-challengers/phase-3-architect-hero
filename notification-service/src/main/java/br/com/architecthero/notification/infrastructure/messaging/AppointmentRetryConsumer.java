package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryHeaders;
import br.com.architecthero.commons.messaging.RetryPolicy;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.notification.application.usecase.GiveUpEmailsUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Consome o tópico de retry dos eventos de agendamento. Espera até o horário combinado e tenta de novo; ao
 * esgotar o limite, envia ao DLQ e marca os e-mails como falhos.
 *
 * <p>Limitação aceita: uma mensagem em espera segura as que estão atrás dela na mesma partição, por no máximo
 * {@value #MAX_WAIT_SECONDS} segundos a cada verificação.
 */
@Component
public class AppointmentRetryConsumer {

    static final long MAX_WAIT_SECONDS = 30;

    private static final Logger log = LoggerFactory.getLogger(AppointmentRetryConsumer.class);
    private static final Duration REDELIVERY_DELAY = Duration.ofSeconds(5);

    private final EventEnvelopeReader reader;
    private final AppointmentEventHandler handler;
    private final RetryPublisher publisher;
    private final RetryPolicy policy;
    private final GiveUpEmailsUseCase giveUpEmails;
    private final ClockProvider clock;

    public AppointmentRetryConsumer(
            EventEnvelopeReader reader,
            AppointmentEventHandler handler,
            RetryPublisher publisher,
            RetryPolicy policy,
            GiveUpEmailsUseCase giveUpEmails,
            ClockProvider clock
    ) {
        this.reader = reader;
        this.handler = handler;
        this.publisher = publisher;
        this.policy = policy;
        this.giveUpEmails = giveUpEmails;
        this.clock = clock;
    }

    @KafkaListener(
            topics = KafkaTopics.NOTIFICATION_SCHEDULING_RETRY,
            groupId = KafkaTopics.NOTIFICATION_CONSUMER_GROUP)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        Instant now = clock.now();
        Instant nextRetryAt = RetryPublisher.nextRetryAt(record);
        if (now.isBefore(nextRetryAt)) {
            long wait = Math.min(Duration.between(now, nextRetryAt).toMillis() + 1, MAX_WAIT_SECONDS * 1000);
            acknowledgment.nack(Duration.ofMillis(Math.max(wait, 1)));
            return;
        }

        String originalTopic = RetryPublisher.headerValue(record, RetryHeaders.ORIGINAL_TOPIC);
        if (originalTopic == null) {
            originalTopic = KafkaTopics.SCHEDULING_EVENTS;
        }
        int attempt = RetryPublisher.attempt(record);

        try {
            EventEnvelope<AppointmentEventPayload> envelope;
            try {
                envelope = reader.read(record.value());
            } catch (InvalidEventException ex) {
                publisher.publishDlq(record, originalTopic, attempt, ex.getClass().getSimpleName(), null);
                acknowledgment.acknowledge();
                return;
            }

            HandlingResult result = handler.handle(envelope);
            switch (result.status()) {
                case OK -> { }
                case PERMANENT_FAILURE -> publisher.publishDlq(record, originalTopic, attempt, result.reason(),
                        envelope.correlationId());
                case TEMPORARY_FAILURE -> {
                    if (policy.shouldRetry(attempt)) {
                        publisher.publishRetry(record, originalTopic, attempt, result.reason(),
                                envelope.correlationId());
                    } else {
                        log.error("Limite de {} tentativas atingido para o evento {}; enviado ao DLQ",
                                policy.maxAttempts(), envelope.eventId());
                        giveUpEmails.execute(new GiveUpEmailsUseCase.Command(envelope.eventId(), result.reason()));
                        publisher.publishDlq(record, originalTopic, attempt, result.reason(),
                                envelope.correlationId());
                    }
                }
            }
            acknowledgment.acknowledge();
        } catch (MessagePublishException ex) {
            log.error("Não foi possível republicar a mensagem; a leitura será entregue de novo: {}", ex.getMessage());
            acknowledgment.nack(REDELIVERY_DELAY);
        }
    }
}
