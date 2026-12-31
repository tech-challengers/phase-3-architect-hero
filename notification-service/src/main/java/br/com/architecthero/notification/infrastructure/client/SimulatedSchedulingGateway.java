package br.com.architecthero.notification.infrastructure.client;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Scheduling simulado, só para testes e para o perfil {@code local}: aceita tudo, a menos que um resultado tenha
 * sido programado. Registra as chamadas recebidas.
 */
public class SimulatedSchedulingGateway implements SchedulingGatewayPort {

    public record Call(UUID appointmentId, AppointmentStatus status) {
    }

    private static final Logger log = LoggerFactory.getLogger(SimulatedSchedulingGateway.class);

    private final ConcurrentLinkedQueue<SchedulingCallResult> scripted = new ConcurrentLinkedQueue<>();
    private final List<Call> calls = new CopyOnWriteArrayList<>();

    @Override
    public SchedulingCallResult confirm(UUID appointmentId, AppointmentStatus status) {
        calls.add(new Call(appointmentId, status));
        SchedulingCallResult next = scripted.poll();
        log.info("Scheduling simulado recebeu a resposta {} da consulta {}", status, appointmentId);
        return next != null ? next : SchedulingCallResult.accepted();
    }

    /** Programa os próximos resultados, na ordem; depois deles, volta a aceitar tudo. */
    public void willReturn(SchedulingCallResult... results) {
        scripted.addAll(List.of(results));
    }

    public List<Call> calls() {
        return List.copyOf(calls);
    }

    public void reset() {
        scripted.clear();
        calls.clear();
    }
}
