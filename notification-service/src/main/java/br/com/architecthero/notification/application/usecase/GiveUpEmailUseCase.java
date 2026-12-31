package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;

import java.util.UUID;

/** Esgotadas as tentativas de um e-mail (lembrete), marca-o como {@code FALHOU}. */
public class GiveUpEmailUseCase implements CommandUseCase<GiveUpEmailUseCase.Command> {

    public record Command(UUID emailId, String error) {
    }

    private final EmailDeliveryRepositoryPort emails;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;

    public GiveUpEmailUseCase(
            EmailDeliveryRepositoryPort emails, TransactionRunnerPort transactionRunner, ClockProvider clock
    ) {
        this.emails = emails;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    @Override
    public void execute(Command command) {
        transactionRunner.runInTransaction(() -> emails.findById(command.emailId())
                .filter(EmailDelivery::isWaiting)
                .ifPresent(delivery -> {
                    delivery.markFailed(command.error(), clock.now());
                    emails.save(delivery);
                }));
    }
}
