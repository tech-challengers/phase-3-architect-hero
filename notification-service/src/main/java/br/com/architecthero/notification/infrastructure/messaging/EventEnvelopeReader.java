package br.com.architecthero.notification.infrastructure.messaging;

import br.com.architecthero.commons.messaging.event.AppointmentEventPayload;
import br.com.architecthero.commons.messaging.event.EventEnvelope;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Lê a mensagem como texto e converte para o envelope de evento de agendamento. */
@Component
public class EventEnvelopeReader {

    private static final TypeReference<EventEnvelope<AppointmentEventPayload>> TYPE = new TypeReference<>() {
    };

    private final JsonMapper jsonMapper;

    public EventEnvelopeReader(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public EventEnvelope<AppointmentEventPayload> read(String message) {
        if (message == null || message.isBlank()) {
            throw new InvalidEventException("Mensagem vazia.", null);
        }
        try {
            return jsonMapper.readValue(message, TYPE);
        } catch (RuntimeException ex) {
            // Sem a mensagem de erro do parser, que pode reproduzir trechos do conteúdo.
            throw new InvalidEventException("Mensagem não corresponde ao envelope de evento.", ex);
        }
    }
}
