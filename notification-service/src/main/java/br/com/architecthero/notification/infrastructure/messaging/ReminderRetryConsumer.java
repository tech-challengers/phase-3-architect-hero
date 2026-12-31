package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryHeaders;
import br.com.architecthero.commons.messaging.RetryPolicy;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.application.usecase.GiveUpEmailUseCase;
import br.com.architecthero.notification.application.usecase.SendEmailUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Nova tentativa de lembretes. A mensagem é o ID do e-mail. Antes de enviar, o caso de uso confere se ainda faz
 * sentido: lembrete de consulta cancelada, abortada ou já iniciada é descartado, não enviado. Ao esgotar o limite,
 * o e-mail vira {@code FALHOU} e a mensagem vai ao único DLQ do serviço.
 */
@Component
public class ReminderRetryConsumer {

    private static final Logger log = LoggerFactory.getLogger(ReminderRetryConsumer.class);
    private static final Duration REDELIVERY_DELAY = Duration.ofSeconds(5);

    private final SendEmailUseCase sendEmail;
    private final GiveUpEmailUseCase giveUpEmail;
    private final RetryPublisher publisher;
    private final RetryPolicy policy;
    private final ClockProvider clock;

    public ReminderRetryConsumer(
            SendEmailUseCase sendEmail,
            GiveUpEmailUseCase giveUpEmail,
            RetryPublisher publisher,
            RetryPolicy policy,
            ClockProvider clock
    ) {
        this.sendEmail = sendEmail;
        this.giveUpEmail = giveUpEmail;
        this.publisher = publisher;
        this.policy = policy;
        this.clock = clock;
    }

    @KafkaListener(
            topics = KafkaTopics.NOTIFICATION_REMINDER_RETRY,
            groupId = KafkaTopics.NOTIFICATION_CONSUMER_GROUP)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        Instant now = clock.now();
        Instant nextRetryAt = RetryPublisher.nextRetryAt(record);
        if (now.isBefore(nextRetryAt)) {
            long wait = Math.min(Duration.between(now, nextRetryAt).toMillis() + 1,
                    AppointmentRetryConsumer.MAX_WAIT_SECONDS * 1000);
            acknowledgment.nack(Duration.ofMillis(Math.max(wait, 1)));
            return;
        }

        String originalHeader = RetryPublisher.headerValue(record, RetryHeaders.ORIGINAL_TOPIC);
        String originalTopic = originalHeader != null ? originalHeader : KafkaTopics.NOTIFICATION_REMINDER_RETRY;
        int attempt = RetryPublisher.attempt(record);
        String correlationId = RetryPublisher.headerValue(record, RetryHeaders.CORRELATION_ID);

        UUID emailId;
        try {
            emailId = UUID.fromString(record.value());
        } catch (RuntimeException ex) {
            log.warn("Mensagem de lembrete inválida enviada ao DLQ (partição {}, offset {})",
                    record.partition(), record.offset());
            if (!publishSafely(() -> publisher.publishDlq(record, originalTopic, attempt, "InvalidMessage", correlationId),
                    acknowledgment)) {
                return;
            }
            acknowledgment.acknowledge();
            return;
        }

        if (correlationId != null) {
            MDC.put("correlationId", correlationId);
        }
        try {
            SendEmailResult result = sendEmail.execute(emailId);
            if (!result.isFailure()) {
                acknowledgment.acknowledge();
                return;
            }
            if (policy.shouldRetry(attempt)) {
                if (publishSafely(() -> publisher.publishReminderRetry(record, originalTopic, attempt,
                        result.error(), correlationId), acknowledgment)) {
                    acknowledgment.acknowledge();
                }
                return;
            }
            log.error("Limite de {} tentativas atingido para o lembrete {}; enviado ao DLQ",
                    policy.maxAttempts(), emailId);
            giveUpEmail.execute(new GiveUpEmailUseCase.Command(emailId, result.error()));
            if (publishSafely(() -> publisher.publishDlq(record, originalTopic, attempt, result.error(), correlationId),
                    acknowledgment)) {
                acknowledgment.acknowledge();
            }
        } catch (RuntimeException ex) {
            log.warn("Falha ao tratar o lembrete {}: {}", emailId, ex.getClass().getSimpleName());
            acknowledgment.nack(REDELIVERY_DELAY);
        } finally {
            MDC.remove("correlationId");
        }
    }

    /** Publica; se falhar, pede nova entrega da leitura e devolve {@code false}. */
    private boolean publishSafely(Runnable publish, Acknowledgment acknowledgment) {
        try {
            publish.run();
            return true;
        } catch (MessagePublishException ex) {
            log.error("Não foi possível republicar a mensagem; a leitura será entregue de novo: {}", ex.getMessage());
            acknowledgment.nack(REDELIVERY_DELAY);
            return false;
        }
    }
}
