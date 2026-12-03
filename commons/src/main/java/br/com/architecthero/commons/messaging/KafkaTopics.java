package br.com.architecthero.commons.messaging;

import br.com.architecthero.commons.domain.enums.AggregateType;

/**
 * Catálogo centralizado de tópicos Kafka, tópicos de retry, DLQs e Consumer Groups.
 *
 * <p>Topologia definida para o projeto:
 * <ul>
 *   <li>2 tópicos principais: cadastro ({@link #REGISTRATION_EVENTS}) e agendamento ({@link #SCHEDULING_EVENTS}).</li>
 *   <li>4 tópicos de retry: 2 para o History Service e 2 para o Notification Service.</li>
 *   <li>Tópico de cadastro é consumido apenas pelo History Service.</li>
 *   <li>Tópico de agendamento é consumido pelo Notification Service e pelo History Service.</li>
 * </ul>
 */
public final class KafkaTopics {

    // Tópicos Principais (produzidos pelo event-producer-service via Outbox Polling)
    public static final String REGISTRATION_EVENTS = "architect-hero.registration.events";
    public static final String SCHEDULING_EVENTS = "architect-hero.scheduling.events";

    // 4 Tópicos de Retry (consumidos pelos consumers regulares de retry)
    public static final String HISTORY_REGISTRATION_RETRY = "architect-hero.history.registration.retry";
    public static final String HISTORY_SCHEDULING_RETRY = "architect-hero.history.scheduling.retry";
    public static final String NOTIFICATION_SCHEDULING_RETRY = "architect-hero.notification.scheduling.retry";
    public static final String NOTIFICATION_REMINDER_RETRY = "architect-hero.notification.reminder.retry";

    // Dead Letter Topics (após esgotar as tentativas de retry)
    public static final String HISTORY_REGISTRATION_DLQ = "architect-hero.history.registration.dlq";
    public static final String HISTORY_SCHEDULING_DLQ = "architect-hero.history.scheduling.dlq";
    public static final String NOTIFICATION_SCHEDULING_DLQ = "architect-hero.notification.scheduling.dlq";

    // Consumer Groups
    public static final String HISTORY_CONSUMER_GROUP = "history-service-group";
    public static final String NOTIFICATION_CONSUMER_GROUP = "notification-service-group";

    private KafkaTopics() {
    }

    /**
     * Resolve o tópico principal de destino a partir do tipo de agregado da tabela Outbox.
     */
    public static String resolveMainTopic(AggregateType aggregateType) {
        return switch (aggregateType) {
            case USER, DOCTOR, UNIT -> REGISTRATION_EVENTS;
            case APPOINTMENT -> SCHEDULING_EVENTS;
        };
    }
}
