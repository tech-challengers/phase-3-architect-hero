package br.com.architecthero.commons.messaging.event;

/**
 * Constantes padronizadas para {@code eventType} em {@link EventEnvelope} e na tabela Outbox.
 */
public final class EventTypes {

    // Cadastro de Usuários (MÉDICO, ENFERMEIRA, PACIENTE)
    public static final String USER_CREATED = "USER_CREATED";
    public static final String USER_UPDATED = "USER_UPDATED";
    public static final String USER_DELETED = "USER_DELETED";

    // Cadastro de Médicos
    public static final String DOCTOR_CREATED = "DOCTOR_CREATED";
    public static final String DOCTOR_UPDATED = "DOCTOR_UPDATED";
    public static final String DOCTOR_DELETED = "DOCTOR_DELETED";

    // Cadastro de Unidades de Atendimento
    public static final String UNIT_CREATED = "UNIT_CREATED";
    public static final String UNIT_UPDATED = "UNIT_UPDATED";
    public static final String UNIT_DELETED = "UNIT_DELETED";

    // Agendamentos
    public static final String APPOINTMENT_CREATED = "APPOINTMENT_CREATED";
    public static final String APPOINTMENT_UPDATED = "APPOINTMENT_UPDATED";
    public static final String APPOINTMENT_DELETED = "APPOINTMENT_DELETED";

    private EventTypes() {
    }
}
