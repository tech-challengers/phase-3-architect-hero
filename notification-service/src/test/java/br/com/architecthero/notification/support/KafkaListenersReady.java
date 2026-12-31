package br.com.architecthero.notification.support;

import br.com.architecthero.commons.messaging.KafkaTopics;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.time.Duration;

import static org.awaitility.Awaitility.await;

/**
 * Os consumers do serviço entram no mesmo grupo e causam um rebalanceamento logo após a inicialização. Publicar
 * durante essa janela atrasa a leitura; os testes de fluxo esperam as partições estarem atribuídas e estáveis.
 */
public final class KafkaListenersReady {

    private KafkaListenersReady() {
    }

    public static void awaitAssigned(KafkaListenerEndpointRegistry registry, KafkaAdmin admin) {
        // O tópico principal pertence ao Event Producer; nos testes, é preciso que exista para haver atribuição.
        admin.createOrModifyTopics(TopicBuilder.name(KafkaTopics.SCHEDULING_EVENTS).partitions(1).replicas(1).build());

        await().atMost(Duration.ofSeconds(60)).during(Duration.ofSeconds(2)).until(() ->
                !registry.getListenerContainers().isEmpty()
                        && registry.getListenerContainers().stream().allMatch(KafkaListenersReady::isAssigned));
    }

    private static boolean isAssigned(MessageListenerContainer container) {
        return container.isRunning()
                && container.getAssignedPartitions() != null
                && !container.getAssignedPartitions().isEmpty();
    }
}
