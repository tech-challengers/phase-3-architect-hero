package br.com.architecthero.notification.infrastructure.messaging;

/** Mensagem que não pode ser lida como evento de agendamento. Não adianta tentar de novo. */
public class InvalidEventException extends RuntimeException {

    public InvalidEventException(String message, Throwable cause) {
        super(message, cause);
    }
}
