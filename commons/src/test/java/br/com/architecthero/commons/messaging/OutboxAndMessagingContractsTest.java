package br.com.architecthero.commons.messaging;

import br.com.architecthero.commons.domain.enums.AggregateType;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.messaging.event.AddressPayload;
import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.messaging.event.ExamResultPayload;
import br.com.architecthero.commons.outbox.OutboxEventData;
import br.com.architecthero.commons.outbox.OutboxStatus;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxAndMessagingContractsTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void shouldResolveMainTopicsByAggregateType() {
        assertThat(KafkaTopics.resolveMainTopic(AggregateType.USER))
                .isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(KafkaTopics.resolveMainTopic(AggregateType.DOCTOR))
                .isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(KafkaTopics.resolveMainTopic(AggregateType.UNIT))
                .isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(KafkaTopics.resolveMainTopic(AggregateType.APPOINTMENT))
                .isEqualTo(KafkaTopics.SCHEDULING_EVENTS);
    }

    @Test
    void shouldTransitionOutboxEventStatus() {
        Instant now = Instant.now();
        OutboxEventData pending = OutboxEventData.pending(
                AggregateType.APPOINTMENT,
                UUID.randomUUID().toString(),
                EventTypes.APPOINTMENT_CREATED,
                EventOperation.CREATED,
                KafkaTopics.SCHEDULING_EVENTS,
                "{}",
                now
        );

        assertThat(pending.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(pending.retryCount()).isZero();

        OutboxEventData failed = pending.markFailed("Kafka timeout", now.plusSeconds(5));
        assertThat(failed.status()).isEqualTo(OutboxStatus.FAILED);
        assertThat(failed.retryCount()).isEqualTo(1);
        assertThat(failed.errorMessage()).isEqualTo("Kafka timeout");

        OutboxEventData published = failed.markPublished(now.plusSeconds(10));
        assertThat(published.status()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(published.errorMessage()).isNull();
    }

    @Test
    void shouldComputeExponentialBackoffForRetryPolicy() {
        RetryPolicy policy = RetryPolicy.DEFAULT;
        assertThat(policy.shouldRetry(1)).isTrue();
        assertThat(policy.shouldRetry(3)).isFalse();
        assertThat(policy.delayForAttempt(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(policy.delayForAttempt(2)).isEqualTo(Duration.ofSeconds(20));
        assertThat(policy.delayForAttempt(3)).isEqualTo(Duration.ofSeconds(40));
    }

    @Test
    void shouldSerializeAndDeserializeAppointmentEventEnvelope() throws Exception {
        AppointmentEventPayload payload = new AppointmentEventPayload(
                UUID.randomUUID(),
                LocalDateTime.of(2026, 12, 10, 14, 30),
                AppointmentStatus.AGENDADO,
                UUID.randomUUID(),
                "Dr. Carlos Silva",
                Specialty.OTORRINO,
                UUID.randomUUID(),
                "Unidade Paulista",
                "contato@paulista.med.br",
                new AddressPayload("Av. Paulista", "500", null, "Bela Vista", "São Paulo", BrazilianState.SP, "01310000"),
                UUID.randomUUID(),
                "João Souza",
                "joao@email.com",
                "11999998888",
                "João Souza",
                List.of(new ExamResultPayload("Nasofibroscopia", "Normal", LocalDateTime.of(2026, 11, 20, 9, 0), null)),
                EventOperation.CREATED
        );

        EventEnvelope<AppointmentEventPayload> envelope = EventEnvelope.of(
                EventTypes.APPOINTMENT_CREATED,
                AggregateType.APPOINTMENT,
                payload.appointmentId().toString(),
                EventOperation.CREATED,
                "corr-123",
                payload
        );

        String json = objectMapper.writeValueAsString(envelope);
        EventEnvelope<?> restored = objectMapper.readValue(json, EventEnvelope.class);

        assertThat(restored.eventId()).isEqualTo(envelope.eventId());
        assertThat(restored.eventType()).isEqualTo(EventTypes.APPOINTMENT_CREATED);
        assertThat(restored.aggregateType()).isEqualTo(AggregateType.APPOINTMENT);
        assertThat(restored.operation()).isEqualTo(EventOperation.CREATED);
    }
}
