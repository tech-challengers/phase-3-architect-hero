package br.com.architecthero.auth.application.port;

import java.util.function.Supplier;

/**
 * Porta de saída para executar um bloco dentro de uma transação de banco,
 * sem acoplar os casos de uso ao Spring ({@code @Transactional}).
 */
public interface TransactionRunner {

    <T> T inTransaction(Supplier<T> action);

    default void inTransaction(Runnable action) {
        inTransaction(() -> {
            action.run();
            return null;
        });
    }
}
