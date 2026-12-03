package br.com.architecthero.commons.messaging.event;

import br.com.architecthero.commons.domain.enums.EventOperation;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Payload de Evento de Cadastro/Atualização/Deleção de Usuário (MÉDICO, PACIENTE ou ENFERMEIRA).
 * Trafegado no tópico {@code architect-hero.registration.events} e consumido pelo History Service.
 */
public record UserEventPayload(
        UUID userId,
        String name,
        String email,
        String phone,
        LocalDate birthDate,
        MaritalStatus maritalStatus,
        UserRole role,
        EventOperation operation
) {
}
