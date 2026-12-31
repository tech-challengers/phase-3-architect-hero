package br.com.architecthero.notification.infrastructure.security;

import br.com.architecthero.notification.application.port.ResponseTokenPort;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;

/**
 * Token = HMAC-SHA256 do {@code notificationId} com um segredo do serviço. Não precisa ser guardado,
 * é o mesmo em todos os e-mails da notificação e é impossível de deduzir sem o segredo.
 */
public class HmacResponseTokenAdapter implements ResponseTokenPort {

    private static final String ALGORITHM = "HmacSHA256";

    private final byte[] secret;

    public HmacResponseTokenAdapter(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("O segredo do token não pode ser vazio.");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String generate(UUID notificationId) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(secret, ALGORITHM));
            byte[] digest = mac.doFinal(notificationId.toString().getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Não foi possível gerar o token de resposta.", ex);
        }
    }

    @Override
    public boolean isValid(UUID notificationId, String token) {
        if (notificationId == null || token == null) {
            return false;
        }
        return MessageDigest.isEqual(
                generate(notificationId).getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8));
    }
}
