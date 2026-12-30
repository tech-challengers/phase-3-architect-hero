package br.com.architecthero.notification.domain.policy;

import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.notification.domain.enums.AbortedBy;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.Notification;

import java.time.Instant;

/**
 * Decide, no momento do envio, se um e-mail ainda faz sentido: não se envia nada para consulta
 * cancelada, encerrada ou já iniciada.
 */
public final class EmailRelevancePolicy {

    private EmailRelevancePolicy() {
    }

    public static boolean shouldSend(EmailType type, Notification notification, Instant now) {
        if (notification.hasStarted(now)) {
            return false;
        }
        return switch (type) {
            case CONFIRMACAO, LEMBRETE -> !notification.isClosed()
                    && notification.getConfirmationStatus() != ConfirmationStatus.ABORTADA;
            case CANCELAMENTO -> notification.getConfirmationStatus() == ConfirmationStatus.ABORTADA
                    && notification.getAbortedBy() == AbortedBy.SCHEDULING;
        };
    }
}
