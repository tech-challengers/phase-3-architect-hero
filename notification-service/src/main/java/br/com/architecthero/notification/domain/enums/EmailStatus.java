package br.com.architecthero.notification.domain.enums;

public enum EmailStatus {
    PENDENTE,
    ENVIANDO,
    ENVIADO,
    AGUARDANDO_RETRY,
    FALHOU,
    DESCARTADO
}
