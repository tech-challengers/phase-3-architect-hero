package br.com.architecthero.notification.application.model;

public record SendEmailResult(Outcome outcome, String error, String correlationId) {

    public enum Outcome {
        /** E-mail enviado. */
        SENT,
        /** Deixou de fazer sentido e foi descartado. */
        DISCARDED,
        /** Nada a fazer: outra instância reservou, já foi enviado ou não existe. */
        SKIPPED,
        /** Falha no envio; o e-mail aguarda nova tentativa. */
        FAILED
    }

    public static SendEmailResult sent() {
        return new SendEmailResult(Outcome.SENT, null, null);
    }

    public static SendEmailResult discarded() {
        return new SendEmailResult(Outcome.DISCARDED, null, null);
    }

    public static SendEmailResult skipped() {
        return new SendEmailResult(Outcome.SKIPPED, null, null);
    }

    /** O {@code correlationId} da notificação acompanha a falha, para a nova tentativa manter o rastro. */
    public static SendEmailResult failed(String error, String correlationId) {
        return new SendEmailResult(Outcome.FAILED, error, correlationId);
    }

    public boolean isFailure() {
        return outcome == Outcome.FAILED;
    }
}
