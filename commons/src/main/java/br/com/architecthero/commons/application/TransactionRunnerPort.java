package br.com.architecthero.commons.application;

import java.util.function.Supplier;

/**
 * Porta de saída para execução atômica em transação de banco de dados (ACID),
 * mantendo a camada de Aplicação livre de dependências do Spring.
 */
public interface TransactionRunnerPort {

    <T> T executeInTransaction(Supplier<T> action);

    default void runInTransaction(Runnable action) {
        executeInTransaction(() -> {
            action.run();
            return null;
        });
    }
}
