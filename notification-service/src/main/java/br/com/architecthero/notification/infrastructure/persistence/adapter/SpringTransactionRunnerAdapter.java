package br.com.architecthero.notification.infrastructure.persistence.adapter;

import br.com.architecthero.commons.application.TransactionRunnerPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.function.Supplier;

@Component
public class SpringTransactionRunnerAdapter implements TransactionRunnerPort {

    @Override
    @Transactional(rollbackFor = Throwable.class)
    public <T> T executeInTransaction(Supplier<T> action) {
        return action.get();
    }

    /**
     * Sobrescrito porque o método padrão da porta chama {@code executeInTransaction} por {@code this},
     * o que ignoraria o proxy transacional.
     */
    @Override
    @Transactional(rollbackFor = Throwable.class)
    public void runInTransaction(Runnable action) {
        action.run();
    }
}
