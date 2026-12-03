package br.com.architecthero.commons.outbox;

/**
 * Estados de processamento de um registro na tabela Outbox.
 */
public enum OutboxStatus {
    PENDING,
    PROCESSING,
    PUBLISHED,
    FAILED
}
