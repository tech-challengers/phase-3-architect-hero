package br.com.architecthero.commons.application;

/**
 * Use Case de comando sem retorno (ex.: deleções, confirmações, cancelamentos).
 *
 * @param <I> Tipo do comando/input
 */
@FunctionalInterface
public interface CommandUseCase<I> {

    void execute(I input);
}
