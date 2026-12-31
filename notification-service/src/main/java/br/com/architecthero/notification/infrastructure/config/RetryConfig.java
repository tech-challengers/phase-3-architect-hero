package br.com.architecthero.notification.infrastructure.config;

import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.RetryPolicy;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class RetryConfig {

    private static final int PARTITIONS = 3;

    /** Política própria do serviço: 8 tentativas, 30 s, multiplicador 2 e máximo de 5 min (valores configuráveis). */
    @Bean
    public RetryPolicy retryPolicy(NotificationProperties properties) {
        NotificationProperties.Retry retry = properties.retry();
        return new RetryPolicy(retry.maxAttempts(), retry.initialDelay(), retry.multiplier(), retry.maxDelay());
    }

    @Bean
    public NewTopic schedulingRetryTopic() {
        return TopicBuilder.name(KafkaTopics.NOTIFICATION_SCHEDULING_RETRY).partitions(PARTITIONS).replicas(1).build();
    }

    @Bean
    public NewTopic reminderRetryTopic() {
        return TopicBuilder.name(KafkaTopics.NOTIFICATION_REMINDER_RETRY).partitions(PARTITIONS).replicas(1).build();
    }

    @Bean
    public NewTopic schedulingDlqTopic() {
        return TopicBuilder.name(KafkaTopics.NOTIFICATION_SCHEDULING_DLQ).partitions(PARTITIONS).replicas(1).build();
    }
}
