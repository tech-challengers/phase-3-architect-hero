package br.com.architecthero.commons.application;

/**
 * Porta de entrada padrão (Use Case) na camada de Aplicação (Clean Architecture).
 *
 * @param <I> Tipo do comando/input
 * @param <O> Tipo do resultado/output
 */
@FunctionalInterface
public interface UseCase<I, O> {

    O execute(I input);
}
