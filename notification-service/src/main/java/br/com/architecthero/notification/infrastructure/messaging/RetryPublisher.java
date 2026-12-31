package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryHeaders;
import br.com.architecthero.commons.messaging.RetryPolicy;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Publica nos tópicos de retry e no DLQ. A mensagem original segue intacta, com a mesma chave. Os cabeçalhos
 * levam só tentativa, limite, tópico de origem, tipo do erro, próximo horário e {@code correlationId}.
 */
@Component
public class RetryPublisher {

    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, String> kafka;
    private final RetryPolicy policy;
    private final ClockProvider clock;

    public RetryPublisher(KafkaTemplate<String, String> kafka, RetryPolicy policy, ClockProvider clock) {
        this.kafka = kafka;
        this.policy = policy;
        this.clock = clock;
    }

    /**
     * Agenda a próxima tentativa de um evento de agendamento.
     *
     * @param failedAttempt número da tentativa que acabou de falhar (1 é o processamento original)
     */
    public void publishRetry(ConsumerRecord<String, String> source, String originalTopic, int failedAttempt,
                             String reason, String correlationId) {
        retry(KafkaTopics.NOTIFICATION_SCHEDULING_RETRY, source.key(), source.value(), originalTopic,
                failedAttempt, reason, correlationId);
    }

    /** Agenda uma nova tentativa de lembrete. A mensagem é o ID do e-mail. */
    public void publishReminderRetry(UUID emailId, int failedAttempt, String reason, String correlationId) {
        retry(KafkaTopics.NOTIFICATION_REMINDER_RETRY, emailId.toString(), emailId.toString(),
                KafkaTopics.NOTIFICATION_REMINDER_RETRY, failedAttempt, reason, correlationId);
    }

    /** Nova tentativa de lembrete, a partir da mensagem recebida (mantém chave, valor e tópico de origem). */
    public void publishReminderRetry(ConsumerRecord<String, String> source, String originalTopic, int failedAttempt,
                                     String reason, String correlationId) {
        retry(KafkaTopics.NOTIFICATION_REMINDER_RETRY, source.key(), source.value(), originalTopic,
                failedAttempt, reason, correlationId);
    }

    private void retry(String topic, String key, String value, String originalTopic, int failedAttempt,
                       String reason, String correlationId) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, value);
        add(record, RetryHeaders.RETRY_ATTEMPT, String.valueOf(failedAttempt + 1));
        add(record, RetryHeaders.MAX_RETRIES, String.valueOf(policy.maxAttempts()));
        add(record, RetryHeaders.ORIGINAL_TOPIC, originalTopic);
        add(record, RetryHeaders.ERROR_REASON, reason);
        add(record, RetryHeaders.NEXT_RETRY_AT, policy.nextRetryAt(clock.now(), failedAttempt).toString());
        add(record, RetryHeaders.CORRELATION_ID, correlationId);
        send(record);
    }

    /** Envia ao DLQ, sem nova tentativa: evento inválido ou limite de tentativas atingido. */
    public void publishDlq(ConsumerRecord<String, String> source, String originalTopic, int attempts,
                           String reason, String correlationId) {
        ProducerRecord<String, String> record = copy(KafkaTopics.NOTIFICATION_SCHEDULING_DLQ, source);
        add(record, RetryHeaders.RETRY_ATTEMPT, String.valueOf(attempts));
        add(record, RetryHeaders.MAX_RETRIES, String.valueOf(policy.maxAttempts()));
        add(record, RetryHeaders.ORIGINAL_TOPIC, originalTopic);
        add(record, RetryHeaders.ERROR_REASON, reason);
        add(record, RetryHeaders.CORRELATION_ID, correlationId);
        send(record);
    }

    /** Lê o próximo horário de tentativa; sem cabeçalho válido, a mensagem já está pronta. */
    public static Instant nextRetryAt(ConsumerRecord<String, String> record) {
        String value = headerValue(record, RetryHeaders.NEXT_RETRY_AT);
        try {
            return value == null ? Instant.EPOCH : Instant.parse(value);
        } catch (RuntimeException ex) {
            return Instant.EPOCH;
        }
    }

    /** Número da tentativa que esta mensagem representa; sem cabeçalho válido, assume a segunda. */
    public static int attempt(ConsumerRecord<String, String> record) {
        String value = headerValue(record, RetryHeaders.RETRY_ATTEMPT);
        try {
            return value == null ? 2 : Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return 2;
        }
    }

    public static String headerValue(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    private static ProducerRecord<String, String> copy(String topic, ConsumerRecord<String, String> source) {
        return new ProducerRecord<>(topic, source.key(), source.value());
    }

    private static void add(ProducerRecord<String, String> record, String name, String value) {
        if (value != null) {
            record.headers().add(name, value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void send(ProducerRecord<String, String> record) {
        try {
            kafka.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MessagePublishException("Publicação interrompida em " + record.topic(), ex);
        } catch (Exception ex) {
            throw new MessagePublishException("Falha ao publicar em " + record.topic(), ex);
        }
    }
}
