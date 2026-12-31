package br.com.architecthero.notification.domain.exception;

import br.com.architecthero.commons.domain.exception.ConflictException;

/** Outra gravação alterou o mesmo agregado depois da leitura. Quem chama deve reler o estado e decidir de novo. */
public class OptimisticConflictException extends ConflictException {

    public OptimisticConflictException(String message) {
        super("CONCURRENT_MODIFICATION", message);
    }
}
