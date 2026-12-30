package br.com.architecthero.notification.application.port;

import br.com.architecthero.notification.application.model.NotificationMessage;

/** Envio ao paciente. Hoje só por e-mail; SMS é uma extensão futura que implementaria esta mesma porta. */
public interface NotificationSenderPort {

    /** Lança exceção se o envio falhar. */
    void send(NotificationMessage message);
}
