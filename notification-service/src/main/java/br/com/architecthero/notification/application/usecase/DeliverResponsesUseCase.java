package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.messaging.RetryPolicy;
import br.com.architecthero.notification.application.model.SchedulingCallResult;
import br.com.architecthero.notification.application.port.SchedulingGatewayPort;
import br.com.architecthero.notification.domain.enums.ResponseDeliveryStatus;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;
import br.com.architecthero.notification.domain.repository.SchedulingResponseRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Comunica ao Scheduling as respostas dos pacientes. A resposta já está salva: o paciente nunca espera esta
 * chamada. A chamada HTTP acontece fora de transação; o resultado é aplicado depois, conforme a tabela do plano:
 * aceita vira entregue, recusa definitiva não se repete, falha temporária e erro de configuração se repetem com
 * espera crescente, e a resposta que não foi aceita até o início da consulta expira.
 */
public class DeliverResponsesUseCase implements UseCase<Integer, DeliverResponsesUseCase.Result> {

    /** Quanto tempo uma instância é dona de uma resposta enquanto a entrega está em curso. */
    public static final Duration LEASE = Duration.ofMinutes(1);

    public record Result(int processed, int delivered, int refused, int expired, int toRetry) {
    }

    private static final Logger log = LoggerFactory.getLogger(DeliverResponsesUseCase.class);

    private final SchedulingResponseRepositoryPort responses;
    private final NotificationRepositoryPort notifications;
    private final SchedulingGatewayPort gateway;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;
    private final RetryPolicy backoff;

    /** @param backoff só a curva de espera é usada: a repetição vai até aceitar, recusar ou expirar */
    public DeliverResponsesUseCase(
            SchedulingResponseRepositoryPort responses,
            NotificationRepositoryPort notifications,
            SchedulingGatewayPort gateway,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock,
            RetryPolicy backoff
    ) {
        this.responses = responses;
        this.notifications = notifications;
        this.gateway = gateway;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
        this.backoff = backoff;
    }

    /** @param batchSize quantas respostas, no máximo, reservar nesta execução */
    @Override
    public Result execute(Integer batchSize) {
        List<UUID> reserved = transactionRunner.executeInTransaction(
                () -> responses.reserveDue(clock.now(), LEASE, batchSize));

        int delivered = 0;
        int refused = 0;
        int expired = 0;
        int toRetry = 0;
        for (UUID id : reserved) {
            switch (deliver(id)) {
                case DELIVERED -> delivered++;
                case REFUSED -> refused++;
                case EXPIRED -> expired++;
                case RETRY -> toRetry++;
                case NOTHING -> { }
            }
        }
        return new Result(reserved.size(), delivered, refused, expired, toRetry);
    }

    private enum Outcome { DELIVERED, REFUSED, EXPIRED, RETRY, NOTHING }

    private record Pending(SchedulingResponse response, Notification notification, Outcome outcome) {
    }

    private Outcome deliver(UUID responseId) {
        Pending pending = transactionRunner.executeInTransaction(() -> prepare(responseId));
        if (pending.outcome() != null) {
            return pending.outcome();
        }

        SchedulingCallResult result;
        try {
            result = gateway.confirm(pending.notification().getAppointmentId(), pending.response().getResponse());
        } catch (RuntimeException ex) {
            result = SchedulingCallResult.temporaryFailure(ex.getClass().getSimpleName());
        }

        SchedulingCallResult callResult = result;
        return transactionRunner.executeInTransaction(() -> apply(responseId, callResult));
    }

    /** Antes de chamar: uma resposta que não foi aceita até o início da consulta deixa de ser enviada. */
    private Pending prepare(UUID responseId) {
        Instant now = clock.now();
        SchedulingResponse response = responses.findById(responseId).orElse(null);
        if (response == null || response.getStatus() != ResponseDeliveryStatus.PENDENTE) {
            return new Pending(null, null, Outcome.NOTHING);
        }
        Notification notification = notifications.findById(response.getNotificationId()).orElseThrow();
        if (notification.hasStarted(now)) {
            response.expire("A consulta começou antes de o Scheduling aceitar a resposta.", now);
            responses.save(response);
            log.error("Resposta {} da consulta {} expirou sem ser entregue: a consulta já começou",
                    responseId, notification.getAppointmentId());
            return new Pending(response, notification, Outcome.EXPIRED);
        }
        return new Pending(response, notification, null);
    }

    private Outcome apply(UUID responseId, SchedulingCallResult result) {
        Instant now = clock.now();
        SchedulingResponse response = responses.findById(responseId).orElseThrow();
        if (response.getStatus() != ResponseDeliveryStatus.PENDENTE) {
            return Outcome.NOTHING;
        }
        switch (result.kind()) {
            case ACCEPTED -> {
                response.markDelivered(now);
                responses.save(response);
                return Outcome.DELIVERED;
            }
            case REFUSED -> {
                response.refuse(result.reason(), now);
                responses.save(response);
                log.warn("Scheduling recusou a resposta {} em definitivo: {}", responseId, result.reason());
                return Outcome.REFUSED;
            }
            case INVALID_REQUEST -> {
                response.refuse(result.reason(), now);
                responses.save(response);
                log.error("Scheduling rejeitou o corpo da resposta {}: erro do Notification. {}",
                        responseId, result.reason());
                return Outcome.REFUSED;
            }
            case FORBIDDEN -> {
                log.error("Scheduling recusou o segredo de serviço ao receber a resposta {}: confira se o "
                        + "NOTIFICATION_CALLBACK_SECRET é igual nos dois serviços", responseId);
                retryLater(response, result.reason(), now);
                return Outcome.RETRY;
            }
            case TEMPORARY_FAILURE -> {
                retryLater(response, result.reason(), now);
                return Outcome.RETRY;
            }
        }
        throw new IllegalStateException("Resultado inesperado: " + result.kind());
    }

    private void retryLater(SchedulingResponse response, String reason, Instant now) {
        // A espera cresce a cada tentativa: 30 s, 1 min, 2 min, 4 min e depois 5 min.
        Duration wait = backoff.delayForAttempt(response.getAttempts() + 1);
        response.scheduleRetry(reason, now.plus(wait), now);
        responses.save(response);
    }
}
