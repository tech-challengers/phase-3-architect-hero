package br.com.architecthero.notification.infrastructure.job;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A cada minuto, envia os lembretes que venceram. Várias instâncias podem rodar sem duplicar envios. */
@Component
@ConditionalOnProperty(name = "notification.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ReminderJob.class);

    private final ReminderDispatcher dispatcher;

    public ReminderJob(ReminderDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @Scheduled(
            fixedDelayString = "${notification.reminders.poll-interval:PT1M}",
            initialDelayString = "${notification.reminders.initial-delay:PT10S}")
    public void run() {
        try {
            dispatcher.dispatchDue();
        } catch (RuntimeException ex) {
            // Uma falha não pode parar o agendamento: a próxima execução tenta de novo.
            log.error("Falha ao processar lembretes: {}", ex.getClass().getSimpleName());
        }
    }
}
