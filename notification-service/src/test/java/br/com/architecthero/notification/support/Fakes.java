package br.com.architecthero.notification.support;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.exception.OptimisticConflictException;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.ProcessedEventRepositoryPort;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Implementações em memória das portas, para testes unitários dos casos de uso. */
public final class Fakes {

    private Fakes() {
    }

    public static class MutableClock implements ClockProvider {
        private Instant now;

        public MutableClock(Instant now) {
            this.now = now;
        }

        public void set(Instant now) {
            this.now = now;
        }

        @Override
        public Instant now() {
            return now;
        }

        @Override
        public ZoneId zoneId() {
            return ZoneId.of("America/Sao_Paulo");
        }
    }

    public static class DirectTransactionRunner implements TransactionRunnerPort {
        @Override
        public <T> T executeInTransaction(Supplier<T> action) {
            return action.get();
        }
    }

    public static class InMemoryNotifications implements NotificationRepositoryPort {
        public final Map<UUID, Notification> store = new LinkedHashMap<>();
        /** Quantas gravações seguintes devem falhar como se outra operação tivesse alterado a notificação. */
        public int conflictsToSimulate;

        @Override
        public Notification save(Notification notification) {
            if (conflictsToSimulate > 0) {
                conflictsToSimulate--;
                throw new OptimisticConflictException("conflito simulado");
            }
            store.put(notification.getId(), notification);
            return notification;
        }

        /**
         * Ao simular conflitos, devolve uma cópia: a alteração feita sobre ela some quando a gravação falha,
         * como o rollback faz no banco.
         */
        @Override
        public Optional<Notification> findById(UUID id) {
            Notification stored = store.get(id);
            if (stored == null) {
                return Optional.empty();
            }
            return Optional.of(conflictsToSimulate > 0 ? copyOf(stored) : stored);
        }

        @Override
        public Optional<Notification> findByAppointmentId(UUID appointmentId) {
            return store.values().stream().filter(n -> n.getAppointmentId().equals(appointmentId)).findFirst();
        }

        private static Notification copyOf(Notification n) {
            return Notification.restore(n.getId(), n.getAppointmentId(), n.getStartsAt(), n.getAppointmentStatus(),
                    n.getDetails(), n.getConfirmationStatus(), n.getAbortedBy(), n.getRespondedAt(),
                    n.getLastEventAt(), n.getCorrelationId(), n.getVersion(), n.getCreatedAt(), n.getUpdatedAt());
        }
    }

    public static class InMemoryEmails implements EmailDeliveryRepositoryPort {
        public final Map<UUID, EmailDelivery> store = new LinkedHashMap<>();

        @Override
        public EmailDelivery save(EmailDelivery delivery) {
            store.put(delivery.getId(), delivery);
            return delivery;
        }

        @Override
        public Optional<EmailDelivery> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<EmailDelivery> findByNotificationIdAndType(UUID notificationId, EmailType type) {
            return store.values().stream()
                    .filter(e -> e.getNotificationId().equals(notificationId) && e.getType() == type).findFirst();
        }

        @Override
        public List<EmailDelivery> findByNotificationId(UUID notificationId) {
            return store.values().stream().filter(e -> e.getNotificationId().equals(notificationId)).toList();
        }

        @Override
        public List<EmailDelivery> findBySourceEventId(UUID sourceEventId) {
            return store.values().stream().filter(e -> sourceEventId.equals(e.getSourceEventId())).toList();
        }

        @Override
        public boolean tryReserve(UUID id, Instant now, Duration lease) {
            EmailDelivery delivery = store.get(id);
            if (delivery == null || delivery.getDueAt().isAfter(now)) {
                return false;
            }
            try {
                delivery.reserve(now, lease);
                return true;
            } catch (RuntimeException ex) {
                return false;
            }
        }

        @Override
        public List<UUID> findDueReminderIds(Instant now, int limit) {
            return store.values().stream()
                    .filter(e -> e.getType() == EmailType.LEMBRETE)
                    .filter(e -> (e.getStatus() == br.com.architecthero.notification.domain.enums.EmailStatus.PENDENTE
                            && !e.getDueAt().isAfter(now))
                            || (e.getStatus() == br.com.architecthero.notification.domain.enums.EmailStatus.ENVIANDO
                            && e.getLeaseUntil() != null && !e.getLeaseUntil().isAfter(now)))
                    .sorted(java.util.Comparator.comparing(EmailDelivery::getDueAt))
                    .limit(limit)
                    .map(EmailDelivery::getId)
                    .toList();
        }

        public List<EmailDelivery> all() {
            return new ArrayList<>(store.values());
        }
    }

    public static class InMemoryProcessedEvents implements ProcessedEventRepositoryPort {
        private final Set<UUID> ids = new HashSet<>();

        @Override
        public boolean register(UUID eventId, UUID appointmentId, Instant processedAt) {
            return ids.add(eventId);
        }
    }

    public static class InMemorySchedulingResponses implements SchedulingResponseRepositoryPort {
        public final Map<UUID, SchedulingResponse> store = new LinkedHashMap<>();

        @Override
        public SchedulingResponse save(SchedulingResponse response) {
            store.put(response.getId(), response);
            return response;
        }

        @Override
        public Optional<SchedulingResponse> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<SchedulingResponse> findByNotificationId(UUID notificationId) {
            return store.values().stream().filter(r -> r.getNotificationId().equals(notificationId)).findFirst();
        }

        @Override
        public List<UUID> reserveDue(Instant now, Duration lease, int limit) {
            List<UUID> reserved = new ArrayList<>();
            for (SchedulingResponse response : store.values()) {
                if (reserved.size() >= limit) {
                    break;
                }
                boolean due = response.getStatus() == br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus.PENDENTE
                        && !response.getNextAttemptAt().isAfter(now)
                        && (response.getLeaseUntil() == null || !response.getLeaseUntil().isAfter(now));
                if (due) {
                    response.reserve(now, lease);
                    reserved.add(response.getId());
                }
            }
            return reserved;
        }
    }
}
