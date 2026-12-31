package br.com.architecthero.notification.infrastructure.job;

import br.com.architecthero.notification.application.usecase.DispatchRemindersUseCase;
import br.com.architecthero.notification.infrastructure.messaging.MessagePublishException;
import br.com.architecthero.notification.infrastructure.messaging.RetryPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Envia os lembretes vencidos e, para os que falharem, publica o ID do e-mail no tópico de retry de lembretes.
 * Se nem a publicação funcionar, o e-mail continua {@code AGUARDANDO_RETRY} sem mensagem, e o aviso fica no log.
 */
@Component
public class ReminderDispatcher {

    static final int BATCH_SIZE = 50;
    private static final int MAX_BATCHES_PER_RUN = 20;

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatcher.class);

    private final DispatchRemindersUseCase dispatchReminders;
    private final RetryPublisher publisher;

    public ReminderDispatcher(DispatchRemindersUseCase dispatchReminders, RetryPublisher publisher) {
        this.dispatchReminders = dispatchReminders;
        this.publisher = publisher;
    }

    /** @return quantos lembretes foram processados nesta execução */
    public int dispatchDue() {
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            DispatchRemindersUseCase.Result result = dispatchReminders.execute(BATCH_SIZE);
            total += result.processed();
            for (DispatchRemindersUseCase.FailedReminder failure : result.failures()) {
                try {
                    publisher.publishReminderRetry(failure.emailId(), 1, failure.error(), failure.correlationId());
                } catch (MessagePublishException ex) {
                    log.error("Lembrete {} falhou e a nova tentativa não pôde ser agendada: {}",
                            failure.emailId(), ex.getMessage());
                }
            }
            if (result.processed() < BATCH_SIZE) {
                break;
            }
        }
        if (total > 0) {
            log.info("Lembretes processados: {}", total);
        }
        return total;
    }
}
