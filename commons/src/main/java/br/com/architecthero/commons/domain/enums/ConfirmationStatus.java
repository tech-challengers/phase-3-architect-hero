package br.com.architecthero.commons.domain.enums;

/**
 * Status de confirmação controlado pelo serviço de Notificação (via link no e-mail SMTP).
 */
public enum ConfirmationStatus {
    PENDENTE,
    CONFIRMADA,
    ABORTADA
}
