package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.notification.application.model.SendEmailResult;
import br.com.architecthero.notification.domain.repository.EmailDeliveryRepositoryPort;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Envia os lembretes que já venceram. Seleciona as linhas e as reserva na mesma transação, para que duas
 * instâncias nunca enviem o mesmo lembrete. Se o serviço ficou fora do ar na hora prevista, o lembrete sai
 * quando ele volta, desde que a consulta ainda não tenha começado (isso é conferido no envio).
 */
public class DispatchRemindersUseCase implements UseCase<Integer, DispatchRemindersUseCase.Result> {

    /** Lembrete cujo envio falhou e precisa de nova tentativa. */
    public record FailedReminder(UUID emailId, String error, String correlationId) {
    }

    public record Result(int processed, List<FailedReminder> failures) {
    }

    private final EmailDeliveryRepositoryPort emails;
    private final SendEmailUseCase sendEmail;
    private final TransactionRunnerPort transactionRunner;
    private final ClockProvider clock;

    public DispatchRemindersUseCase(
            EmailDeliveryRepositoryPort emails,
            SendEmailUseCase sendEmail,
            TransactionRunnerPort transactionRunner,
            ClockProvider clock
    ) {
        this.emails = emails;
        this.sendEmail = sendEmail;
        this.transactionRunner = transactionRunner;
        this.clock = clock;
    }

    /** @param batchSize quantos lembretes, no máximo, reservar nesta execução */
    @Override
    public Result execute(Integer batchSize) {
        List<UUID> reserved = transactionRunner.executeInTransaction(() -> {
            Instant now = clock.now();
            List<UUID> reservedIds = new ArrayList<>();
            for (UUID id : emails.findDueReminderIds(now, batchSize)) {
                if (emails.tryReserve(id, now, SendEmailUseCase.LEASE)) {
                    reservedIds.add(id);
                }
            }
            return reservedIds;
        });

        List<FailedReminder> failures = new ArrayList<>();
        for (UUID id : reserved) {
            SendEmailResult result = sendEmail.executeReserved(id);
            if (result.isFailure()) {
                failures.add(new FailedReminder(id, result.error(), result.correlationId()));
            }
        }
        return new Result(reserved.size(), failures);
    }
}
