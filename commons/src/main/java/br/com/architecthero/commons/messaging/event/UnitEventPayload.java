package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.EventOperation;

import java.util.UUID;

/**
 * Payload de Evento de Cadastro/Atualização/Deleção de Unidade de Atendimento.
 * Trafegado no tópico {@code architect-hero.registration.events} e consumido pelo History Service.
 */
public record UnitEventPayload(
        UUID unitId,
        String name,
        String contactEmail,
        String phone,
        AddressPayload address,
        boolean active,
        EventOperation operation
) {
}
