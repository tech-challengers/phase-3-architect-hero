package br.com.architecthero.commons.application;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Abstração de relógio para tornar regras temporais (ex.: agendamentos e lembretes) 100% testáveis.
 */
public interface ClockProvider {

    Instant now();

    ZoneId zoneId();

    default LocalDateTime localDateTimeNow() {
        return LocalDateTime.ofInstant(now(), zoneId());
    }

    static ClockProvider systemDefault() {
        ZoneId saoPaulo = ZoneId.of("America/Sao_Paulo");
        return new ClockProvider() {
            @Override
            public Instant now() {
                return Instant.now();
            }

            @Override
            public ZoneId zoneId() {
                return saoPaulo;
            }
        };
    }
}
