package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.domain.enums.AggregateType;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Consome os eventos de agendamento. Falha temporária vai para o tópico de retry; evento inválido vai direto
 * ao DLQ, sem travar a fila. A leitura só é confirmada depois de a mensagem ter sido tratada ou republicada;
 * se nem a republicação funcionar, não é confirmada e o Kafka entrega de novo.
 */
@Component
public class AppointmentEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(AppointmentEventConsumer.class);
    private static final Duration REDELIVERY_DELAY = Duration.ofSeconds(5);

    private final EventEnvelopeReader reader;
    private final AppointmentEventHandler handler;
    private final RetryPublisher publisher;

    public AppointmentEventConsumer(
            EventEnvelopeReader reader, AppointmentEventHandler handler, RetryPublisher publisher
    ) {
        this.reader = reader;
        this.handler = handler;
        this.publisher = publisher;
    }

    @KafkaListener(
            topics = KafkaTopics.SCHEDULING_EVENTS,
            groupId = KafkaTopics.NOTIFICATION_CONSUMER_GROUP)
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        try {
            EventEnvelope<AppointmentEventPayload> envelope;
            try {
                envelope = reader.read(record.value());
            } catch (InvalidEventException ex) {
                log.warn("Mensagem ilegível enviada ao DLQ (partição {}, offset {})", record.partition(), record.offset());
                publisher.publishDlq(record, record.topic(), 1, ex.getClass().getSimpleName(), null);
                acknowledgment.acknowledge();
                return;
            }
            if (envelope.aggregateType() != AggregateType.APPOINTMENT) {
                acknowledgment.acknowledge();
                return;
            }

            HandlingResult result = handler.handle(envelope);
            switch (result.status()) {
                case OK -> { }
                case PERMANENT_FAILURE -> publisher.publishDlq(record, record.topic(), 1, result.reason(),
                        envelope.correlationId());
                case TEMPORARY_FAILURE -> publisher.publishRetry(record, record.topic(), 1, result.reason(),
                        envelope.correlationId());
            }
            acknowledgment.acknowledge();
        } catch (MessagePublishException ex) {
            log.error("Não foi possível republicar a mensagem; a leitura será entregue de novo: {}", ex.getMessage());
            acknowledgment.nack(REDELIVERY_DELAY);
        }
    }
}
