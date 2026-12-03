package br.com.architecthero.commons.messaging;

import br.com.architecthero.commons.domain.exception.ValidationException;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Política reutilizável de retry com backoff exponencial para os consumers do Kafka
 * (Notification Service e History Service).
 */
public record RetryPolicy(
        int maxAttempts,
        Duration initialDelay,
        double multiplier,
        Duration maxDelay
) {

    public static final RetryPolicy DEFAULT = new RetryPolicy(
            3,
            Duration.ofSeconds(10),
            2.0,
            Duration.ofMinutes(5)
    );

    public RetryPolicy {
        if (maxAttempts < 1) {
            throw new ValidationException("INVALID_RETRY_POLICY", "maxAttempts must be >= 1");
        }
        Objects.requireNonNull(initialDelay, "initialDelay must not be null");
        if (multiplier < 1.0) {
            throw new ValidationException("INVALID_RETRY_POLICY", "multiplier must be >= 1.0");
        }
        Objects.requireNonNull(maxDelay, "maxDelay must not be null");
    }

    public boolean shouldRetry(int currentAttempt) {
        return currentAttempt < maxAttempts;
    }

    public Duration delayForAttempt(int attemptNumber) {
        if (attemptNumber <= 0) {
            return initialDelay;
        }
        long millis = Math.round(initialDelay.toMillis() * Math.pow(multiplier, attemptNumber - 1));
        Duration computed = Duration.ofMillis(millis);
        return computed.compareTo(maxDelay) > 0 ? maxDelay : computed;
    }

    public Instant nextRetryAt(Instant now, int nextAttemptNumber) {
        Objects.requireNonNull(now, "now must not be null");
        return now.plus(delayForAttempt(nextAttemptNumber));
    }
}
