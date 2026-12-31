package br.com.architecthero.notification.domain.repository;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventRepositoryPort {

    /**
     * Registra o evento como processado.
     *
     * @return {@code true} se for a primeira vez; {@code false} se o {@code eventId} já existia
     */
    boolean register(UUID eventId, UUID appointmentId, Instant processedAt);
}
