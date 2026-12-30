package br.com.architecthero.notification.infrastructure.messaging;

/** Resultado do tratamento de um evento: sucesso, falha temporária (vale retentar) ou permanente (vai ao DLQ). */
public record HandlingResult(Status status, String reason) {

    public enum Status { OK, TEMPORARY_FAILURE, PERMANENT_FAILURE }

    public static HandlingResult ok() {
        return new HandlingResult(Status.OK, null);
    }

    public static HandlingResult temporary(String reason) {
        return new HandlingResult(Status.TEMPORARY_FAILURE, reason);
    }

    public static HandlingResult permanent(String reason) {
        return new HandlingResult(Status.PERMANENT_FAILURE, reason);
    }
}
