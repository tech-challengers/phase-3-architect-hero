package br.com.architecthero.notification.application.port;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.SchedulingCallResult;

import java.util.UUID;

/** Comunica ao Scheduling a resposta do paciente. */
public interface SchedulingGatewayPort {

    /**
     * Informa o novo status da consulta ({@code CONFIRMADO} ou {@code CANCELADO}). Repetir a chamada é seguro: o
     * Scheduling devolve sucesso se a consulta já estiver nesse status. Não lança exceção por resultado HTTP nem
     * por falha de rede: tudo vira um {@link SchedulingCallResult}.
     */
    SchedulingCallResult confirm(UUID appointmentId, AppointmentStatus status);
}
