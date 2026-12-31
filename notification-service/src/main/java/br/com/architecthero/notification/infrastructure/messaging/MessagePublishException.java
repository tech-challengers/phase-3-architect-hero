package br.com.architecthero.notification.infrastructure.messaging;

/** Falha ao publicar no retry ou no DLQ. A leitura original não deve ser confirmada. */
public class MessagePublishException extends RuntimeException {

    public MessagePublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
