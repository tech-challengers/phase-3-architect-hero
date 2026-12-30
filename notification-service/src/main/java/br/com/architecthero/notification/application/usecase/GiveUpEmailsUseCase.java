package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.notification.domain.enums.EmailType;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;

import java.time.Instant;
import java.util.UUID;

/**
 * Esgotado o limite de tentativas de um evento, marca como {@code FALHOU} os e-mails dele que não foram enviados.
 * Os lembretes seguem outro fluxo e ficam de fora.
 */
public class GiveUpEmailsUseCase implements UseCase<GiveUpEmailsUseCase.Command, Integer> {

    public record Command(UUID eventId, String error) {
    }

    private final EmailDeliveryRepositoryPort emails;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;

    public GiveUpEmailsUseCase(
            EmailDeliveryRepositoryPort emails, TransactionRunnerPort transactionRunner, ClockProvider clock
    ) {
        this.emails = emails;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    /** @return quantos e-mails foram marcados como falhos */
    @Override
    public Integer execute(Command command) {
        return transactionRunner.executeInTransaction(() -> {
            Instant now = clock.now();
            int count = 0;
            for (EmailDelivery delivery : emails.findBySourceEventId(command.eventId())) {
                if (delivery.getType() != EmailType.LEMBRETE && delivery.isWaiting()) {
                    delivery.markFailed(command.error(), now);
                    emails.save(delivery);
                    count++;
                }
            }
            return count;
        });
    }
}
