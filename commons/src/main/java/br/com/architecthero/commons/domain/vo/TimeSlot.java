package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.model.ValueObject;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;
import java.util.Objects;

/**
 * Value Object que encapsula data/horário de consulta e valida regras de negócio de agendamento:
 * - Proibido agendar em finais de semana (sábado e domingo).
 * - Permitido apenas dentro do horário comercial padrão (08:00 às 18:00).
 */
public record TimeSlot(LocalDateTime dateTime) implements ValueObject {

    public static final LocalTime DEFAULT_BUSINESS_START = LocalTime.of(8, 0);
    public static final LocalTime DEFAULT_BUSINESS_END = LocalTime.of(18, 0);

    public TimeSlot {
        Objects.requireNonNull(dateTime, "dateTime must not be null");
    }

    public boolean isWeekend() {
        DayOfWeek day = dateTime.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }

    public boolean isWithinBusinessHours() {
        return isWithinBusinessHours(DEFAULT_BUSINESS_START, DEFAULT_BUSINESS_END);
    }

    public boolean isWithinBusinessHours(LocalTime startInclusive, LocalTime endExclusive) {
        LocalTime time = dateTime.toLocalTime();
        return !time.isBefore(startInclusive) && time.isBefore(endExclusive);
    }

    /**
     * Valida as invariantes padrão de agendamento (dias úteis e horário comercial 08:00-18:00).
     * Lança {@link BusinessRuleException} quando alguma regra é violada.
     */
    public void validateForScheduling() {
        if (isWeekend()) {
            throw new BusinessRuleException(
                    "WEEKEND_APPOINTMENT_NOT_ALLOWED",
                    "Não é permitido agendar consultas em finais de semana.",
                    Map.of("dateTime", dateTime.toString(), "dayOfWeek", dateTime.getDayOfWeek().name())
            );
        }
        if (!isWithinBusinessHours()) {
            throw new BusinessRuleException(
                    "OUTSIDE_BUSINESS_HOURS",
                    "Agendamento permitido apenas em horário comercial (08:00 às 18:00).",
                    Map.of("dateTime", dateTime.toString(), "time", dateTime.toLocalTime().toString())
            );
        }
    }

    public void validateNotInPast(LocalDateTime referenceNow) {
        Objects.requireNonNull(referenceNow, "referenceNow must not be null");
        if (dateTime.isBefore(referenceNow)) {
            throw new BusinessRuleException(
                    "PAST_APPOINTMENT_NOT_ALLOWED",
                    "Não é permitido agendar consultas no passado.",
                    Map.of("dateTime", dateTime.toString(), "referenceNow", referenceNow.toString())
            );
        }
    }

    public LocalDateTime endTime(Duration duration) {
        Objects.requireNonNull(duration, "duration must not be null");
        return dateTime.plus(duration);
    }

    public boolean overlapsWith(TimeSlot other, Duration slotDuration) {
        Objects.requireNonNull(other, "other must not be null");
        Objects.requireNonNull(slotDuration, "slotDuration must not be null");
        LocalDateTime thisEnd = this.endTime(slotDuration);
        LocalDateTime otherEnd = other.endTime(slotDuration);
        return this.dateTime.isBefore(otherEnd) && other.dateTime.isBefore(thisEnd);
    }
}
