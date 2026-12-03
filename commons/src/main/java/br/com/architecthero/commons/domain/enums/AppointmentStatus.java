package br.com.architecthero.commons.domain.enums;

/**
 * Ciclo de vida da consulta médica no serviço de agendamento e histórico.
 */
public enum AppointmentStatus {
    AGENDADO,
    CONFIRMADO,
    CANCELADO,
    CONCLUIDO,
    NAO_COMPARECEU
}
