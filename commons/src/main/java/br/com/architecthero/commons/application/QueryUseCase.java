package br.com.architecthero.commons.application;

/**
 * Use Case de consulta sem parâmetros de entrada.
 *
 * @param <O> Tipo do resultado/output
 */
@FunctionalInterface
public interface QueryUseCase<O> {

    O execute();
}
