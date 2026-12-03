package br.com.architecthero.commons.domain.enums;

/**
 * Tipos de agregados que geram eventos de domínio, registros Outbox e eventos Kafka.
 */
public enum AggregateType {
    USER,
    DOCTOR,
    UNIT,
    APPOINTMENT
}
