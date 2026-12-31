package br.com.architecthero.notification.support;

import br.com.architecthero.notification.application.model.NotificationMessage;
import br.com.architecthero.notification.application.port.NotificationSenderPort;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Remetente que falha um número controlado de vezes e registra o que enviou, por destinatário. */
public class ControllableSender implements NotificationSenderPort {

    public final AtomicInteger failuresLeft = new AtomicInteger();
    public final Map<String, Integer> sentTo = new ConcurrentHashMap<>();
    /** Executado a cada falha simulada, antes de lançar o erro. */
    public volatile Runnable onFailure = () -> { };

    public void reset() {
        failuresLeft.set(0);
        sentTo.clear();
        onFailure = () -> { };
    }

    @Override
    public void send(NotificationMessage message) {
        if (failuresLeft.get() > 0) {
            failuresLeft.decrementAndGet();
            onFailure.run();
            throw new IllegalStateException("SMTP fora do ar para " + message.recipient());
        }
        sentTo.merge(message.recipient(), 1, Integer::sum);
    }
}
