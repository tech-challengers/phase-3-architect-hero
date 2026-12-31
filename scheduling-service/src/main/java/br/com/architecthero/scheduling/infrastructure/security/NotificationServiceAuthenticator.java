package br.com.architecthero.scheduling.infrastructure.security;

import br.com.architecthero.commons.domain.exception.ForbiddenException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Component
public class NotificationServiceAuthenticator {

    private final String expectedKey;

    public NotificationServiceAuthenticator(
            @Value("${scheduling.security.notification-callback-secret:}") String expectedKey
    ) {
        this.expectedKey = expectedKey;
    }

    public void authenticate(String providedKey) {
        if (expectedKey.isBlank()
                || providedKey == null
                || !MessageDigest.isEqual(
                        expectedKey.getBytes(StandardCharsets.UTF_8),
                        providedKey.getBytes(StandardCharsets.UTF_8)
                )) {
            throw new ForbiddenException("Chave de serviço do notification-service inválida.");
        }
    }
}
