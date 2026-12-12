package br.com.architecthero.scheduling.infrastructure.persistence.adapter;

import br.com.architecthero.scheduling.application.port.out.TransactionRunnerPort;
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
}
