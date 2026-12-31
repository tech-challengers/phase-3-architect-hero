package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.ConfirmationStatus;
import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.application.port.NotificationSenderPort;
import br.com.architecthero.notification.application.port.ResponseTokenPort;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.policy.EmailRelevancePolicy;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;
import br.com.architecthero.notification.domain.repository.NotificationRepositoryPort;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Envia um e-mail já registrado: reserva a linha, confere se ainda faz sentido, envia fora de transação
 * e registra o resultado. Se o serviço cair durante o envio, a reserva vence e outro envio pode retomá-lo.
 */
public class SendEmailUseCase implements UseCase<UUID, SendEmailResult> {

    public static final Duration LEASE = Duration.ofMinutes(2);

    private final EmailDeliveryRepositoryPort emails;
    private final NotificationRepositoryPort notifications;
    private final NotificationSenderPort sender;
    private final ResponseTokenPort tokens;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;
    private final String publicBaseUrl;

    public SendEmailUseCase(
            EmailDeliveryRepositoryPort emails,
            NotificationRepositoryPort notifications,
            NotificationSenderPort sender,
            ResponseTokenPort tokens,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock,
            String publicBaseUrl
    ) {
        this.emails = emails;
        this.notifications = notifications;
        this.sender = sender;
        this.tokens = tokens;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
    }

    /** Reserva o e-mail e o envia. Se outra instância já o reservou, não faz nada. */
    @Override
    public SendEmailResult execute(UUID emailId) {
        boolean reserved = transactionRunner.executeInTransaction(
                () -> emails.tryReserve(emailId, clock.now(), LEASE));
        return reserved ? executeReserved(emailId) : SendEmailResult.skipped();
    }

    /**
     * Envia um e-mail que o chamador já reservou (por exemplo, o job de lembretes, que reserva dentro da
     * mesma transação em que seleciona as linhas).
     */
    public SendEmailResult executeReserved(UUID emailId) {
        Prepared prepared = transactionRunner.executeInTransaction(() -> prepare(emailId));
        if (prepared.result() != null) {
            return prepared.result();
        }

        String failure = null;
        try {
            sender.send(toMessage(prepared.delivery(), prepared.notification()));
        } catch (RuntimeException ex) {
            // Só o tipo do erro: a mensagem de exceções de e-mail pode conter o endereço do paciente.
            failure = ex.getClass().getSimpleName();
        }

        String error = failure;
        String correlationId = prepared.notification().getCorrelationId();
        return transactionRunner.executeInTransaction(() -> finish(emailId, error, correlationId));
    }

    private Prepared prepare(UUID emailId) {
        Instant now = clock.now();
        EmailDelivery delivery = emails.findById(emailId).orElse(null);
        if (delivery == null) {
            return Prepared.of(SendEmailResult.skipped());
        }
        Notification notification = notifications.findById(delivery.getNotificationId()).orElseThrow();

        if (!EmailRelevancePolicy.shouldSend(delivery.getType(), notification, now)) {
            delivery.discard(now);
            emails.save(delivery);
            return Prepared.of(SendEmailResult.discarded());
        }
        return new Prepared(delivery, notification, null);
    }

    private SendEmailResult finish(UUID emailId, String error, String correlationId) {
        Instant now = clock.now();
        EmailDelivery delivery = emails.findById(emailId).orElseThrow();
        if (error == null) {
            delivery.markSent(now);
            emails.save(delivery);
            return SendEmailResult.sent();
        }
        delivery.markRetryPending(error, now);
        emails.save(delivery);
        return SendEmailResult.failed(error, correlationId);
    }

    private NotificationMessage toMessage(EmailDelivery delivery, Notification notification) {
        AppointmentDetails details = notification.getDetails();
        // Só quem ainda não respondeu recebe o link; quem já confirmou recebe o contato da unidade.
        String link = notification.getConfirmationStatus() == ConfirmationStatus.PENDENTE
                ? publicBaseUrl + "/api/v1/notifications/" + notification.getId()
                        + "?token=" + tokens.generate(notification.getId())
                : null;
        return new NotificationMessage(
                delivery.getType(),
                details.patientEmail(),
                details.patientName(),
                details.beneficiaryName(),
                notification.getStartsAt().atZone(clock.zoneId()),
                details.doctorName(),
                details.unitName(),
                details.unitAddress(),
                details.unitContactEmail(),
                link);
    }

    private record Prepared(EmailDelivery delivery, Notification notification, SendEmailResult result) {
        static Prepared of(SendEmailResult result) {
            return new Prepared(null, null, result);
        }
    }
}
