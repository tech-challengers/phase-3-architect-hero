package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.Specialty;

import java.util.UUID;

/**
 * Payload de Evento de Cadastro/Atualização/Deleção de Médico.
 * Trafegado no tópico {@code architect-hero.registration.events} e consumido pelo History Service.
 */
public record DoctorEventPayload(
        UUID doctorId,
        UUID userId,
        String name,
        String email,
        String phone,
        String crm,
        Specialty specialty,
        boolean active,
        EventOperation operation
) {
}
