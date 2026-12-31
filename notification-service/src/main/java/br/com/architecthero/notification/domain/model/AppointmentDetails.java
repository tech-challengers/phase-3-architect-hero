package br.com.architecthero.notification.domain.model;

/**
 * Dados da consulta usados nos e-mails e na página de resposta. Não inclui especialidade, telefone
 * nem resultados de exames, porque nada os utiliza.
 */
public record AppointmentDetails(
        String patientName,
        String patientEmail,
        String beneficiaryName,
        String doctorName,
        String unitName,
        String unitAddress,
        String unitContactEmail
) {
}
