package br.com.architecthero.notification.infrastructure.job;

import br.com.architecthero.notification.application.usecase.DeliverResponsesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A cada 10 segundos, comunica ao Scheduling as respostas pendentes dos pacientes. */
@Component
@ConditionalOnProperty(name = "notification.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class ResponseDeliveryJob {

    static final int BATCH_SIZE = 20;
    private static final int MAX_BATCHES_PER_RUN = 20;

    private static final Logger log = LoggerFactory.getLogger(ResponseDeliveryJob.class);

    private final DeliverResponsesUseCase deliverResponses;

    public ResponseDeliveryJob(DeliverResponsesUseCase deliverResponses) {
        this.deliverResponses = deliverResponses;
    }

    @Scheduled(
            fixedDelayString = "${notification.scheduling.poll-interval:PT10S}",
            initialDelayString = "${notification.scheduling.initial-delay:PT5S}")
    public void run() {
        try {
            runOnce();
        } catch (RuntimeException ex) {
            // Uma falha não pode parar o agendamento: a próxima execução tenta de novo.
            log.error("Falha ao entregar respostas ao Scheduling: {}", ex.getClass().getSimpleName());
        }
    }

    /** @return quantas respostas foram processadas */
    int runOnce() {
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            DeliverResponsesUseCase.Result result = deliverResponses.execute(BATCH_SIZE);
            total += result.processed();
            if (result.processed() < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }
}
