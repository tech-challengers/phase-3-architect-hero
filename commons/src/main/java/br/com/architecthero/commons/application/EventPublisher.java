package br.com.architecthero.commons.application;

import br.com.architecthero.commons.domain.model.DomainEvent;

import java.util.Collection;

/**
 * Porta de saída da camada de Aplicação para publicação de eventos de domínio
 * (ex.: persistência na tabela Outbox na mesma transação da entidade).
 */
@FunctionalInterface
public interface EventPublisher {

    void publish(DomainEvent event);

    default void publishAll(Collection<? extends DomainEvent> events) {
        if (events != null) {
            events.forEach(this::publish);
        }
    }
}
