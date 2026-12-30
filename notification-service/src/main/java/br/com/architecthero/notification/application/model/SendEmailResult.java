package br.com.architecthero.notification.application.model;

public record SendEmailResult(Outcome outcome, String error) {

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
        return new SendEmailResult(Outcome.SENT, null);
    }

    public static SendEmailResult discarded() {
        return new SendEmailResult(Outcome.DISCARDED, null);
    }

    public static SendEmailResult skipped() {
        return new SendEmailResult(Outcome.SKIPPED, null);
    }

    public static SendEmailResult failed(String error) {
        return new SendEmailResult(Outcome.FAILED, error);
    }

    public boolean isFailure() {
        return outcome == Outcome.FAILED;
    }
}
