package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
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

    @Override
    public SendEmailResult execute(UUID emailId) {
        Reservation reservation = transactionRunner.executeInTransaction(() -> reserve(emailId));
        if (reservation.result() != null) {
            return reservation.result();
        }

        EmailDelivery delivery = reservation.delivery();
        Notification notification = reservation.notification();

        String failure = null;
        try {
            sender.send(toMessage(delivery, notification));
        } catch (RuntimeException ex) {
            // Só o tipo do erro: a mensagem de exceções de e-mail pode conter o endereço do paciente.
            failure = ex.getClass().getSimpleName();
        }

        String error = failure;
        return transactionRunner.executeInTransaction(() -> finish(emailId, error));
    }

    private Reservation reserve(UUID emailId) {
        Instant now = clock.now();
        EmailDelivery delivery = emails.findById(emailId).orElse(null);
        if (delivery == null || !emails.tryReserve(emailId, now, LEASE)) {
            return Reservation.of(SendEmailResult.skipped());
        }
        delivery = emails.findById(emailId).orElseThrow();
        Notification notification = notifications.findById(delivery.getNotificationId()).orElseThrow();

        if (!EmailRelevancePolicy.shouldSend(delivery.getType(), notification, now)) {
            delivery.discard(now);
            emails.save(delivery);
            return Reservation.of(SendEmailResult.discarded());
        }
        return new Reservation(delivery, notification, null);
    }

    private SendEmailResult finish(UUID emailId, String error) {
        Instant now = clock.now();
        EmailDelivery delivery = emails.findById(emailId).orElseThrow();
        if (error == null) {
            delivery.markSent(now);
            emails.save(delivery);
            return SendEmailResult.sent();
        }
        delivery.markRetryPending(error, now);
        emails.save(delivery);
        return SendEmailResult.failed(error);
    }

    private NotificationMessage toMessage(EmailDelivery delivery, Notification notification) {
        AppointmentDetails details = notification.getDetails();
        String link = publicBaseUrl + "/api/v1/notifications/" + notification.getId()
                + "?token=" + tokens.generate(notification.getId());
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

    private record Reservation(EmailDelivery delivery, Notification notification, SendEmailResult result) {
        static Reservation of(SendEmailResult result) {
            return new Reservation(null, null, result);
        }
    }
}
