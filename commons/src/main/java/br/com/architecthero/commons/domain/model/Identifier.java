package br.com.architecthero.commons.domain.model;

/**
 * Contrato base para identificadores fortemente tipados no domínio (Value Objects de identidade).
 *
 * @param <T> Tipo subjacente do identificador (ex.: UUID, Long, String)
 */
public interface Identifier<T> extends ValueObject {

    T value();
}
