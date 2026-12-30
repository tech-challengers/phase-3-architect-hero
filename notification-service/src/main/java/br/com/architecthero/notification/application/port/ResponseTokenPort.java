package br.com.architecthero.notification.application.port;

import java.util.UUID;

public interface ResponseTokenPort {

    /** Token do link de resposta: o mesmo para o mesmo {@code notificationId}. */
    String generate(UUID notificationId);

    boolean isValid(UUID notificationId, String token);
}
