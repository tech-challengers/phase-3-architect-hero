package br.com.architecthero.commons.messaging;

/**
 * Headers Kafka padronizados para controle de retry pelos consumers regulares.
 */
public final class RetryHeaders {

    public static final String RETRY_ATTEMPT = "X-Retry-Attempt";
    public static final String MAX_RETRIES = "X-Max-Retries";
    public static final String ORIGINAL_TOPIC = "X-Original-Topic";
    public static final String ERROR_REASON = "X-Error-Reason";
    public static final String NEXT_RETRY_AT = "X-Next-Retry-At";
    public static final String CORRELATION_ID = "X-Correlation-Id";

    private RetryHeaders() {
    }
}
