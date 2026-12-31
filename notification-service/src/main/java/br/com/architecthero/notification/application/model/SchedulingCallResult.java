package br.com.architecthero.notification.application.model;

/** Resultado da chamada ao Scheduling, já classificado. O motivo nunca contém dados pessoais nem o segredo. */
public record SchedulingCallResult(Kind kind, String reason) {

    public enum Kind {
        /** {@code 200}: aplicada, ou a consulta já estava nesse status. */
        ACCEPTED,
        /** {@code 404} ou {@code 422}: recusada em definitivo (consulta inexistente, cancelada ou encerrada). */
        REFUSED,
        /** {@code 400}: o corpo foi rejeitado, o que indica erro do próprio Notification. */
        INVALID_REQUEST,
        /** {@code 401} ou {@code 403}: segredo ausente ou diferente; é configuração, e a chamada deve ser repetida. */
        FORBIDDEN,
        /** {@code 5xx}, sem resposta ou qualquer outro resultado inesperado: tentar de novo mais tarde. */
        TEMPORARY_FAILURE
    }

    public static SchedulingCallResult accepted() {
        return new SchedulingCallResult(Kind.ACCEPTED, null);
    }

    public static SchedulingCallResult refused(String reason) {
        return new SchedulingCallResult(Kind.REFUSED, reason);
    }

    public static SchedulingCallResult invalidRequest(String reason) {
        return new SchedulingCallResult(Kind.INVALID_REQUEST, reason);
    }

    public static SchedulingCallResult forbidden(String reason) {
        return new SchedulingCallResult(Kind.FORBIDDEN, reason);
    }

    public static SchedulingCallResult temporaryFailure(String reason) {
        return new SchedulingCallResult(Kind.TEMPORARY_FAILURE, reason);
    }
}
