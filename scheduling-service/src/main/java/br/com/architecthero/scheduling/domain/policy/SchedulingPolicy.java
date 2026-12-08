package br.com.architecthero.scheduling.domain.policy;

import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.scheduling.domain.model.Appointment;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class SchedulingPolicy {

    public static final Duration SLOT_DURATION = Duration.ofMinutes(30);

    private SchedulingPolicy() {
    }

    public static List<TimeSlot> generateDailyBusinessSlots(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        if (EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY).contains(dayOfWeek)) {
            List<TimeSlot> slots = new ArrayList<>();
            LocalTime cursor = TimeSlot.DEFAULT_BUSINESS_START;
            while (cursor.isBefore(TimeSlot.DEFAULT_BUSINESS_END)) {
                slots.add(new TimeSlot(LocalDateTime.of(date, cursor)));
                cursor = cursor.plus(SLOT_DURATION);
            }
            return List.copyOf(slots);
        }
        return List.of();
    }

    public static List<LocalDateTime> filterAvailableSlots(
            LocalDate date,
            List<Appointment> doctorAppointmentsOnDate,
            LocalDateTime currentLocalDateTime
    ) {
        Objects.requireNonNull(currentLocalDateTime, "currentLocalDateTime must not be null");
        List<Appointment> activeAppointments = doctorAppointmentsOnDate == null
                ? List.of()
                : doctorAppointmentsOnDate.stream().filter(Appointment::isActive).toList();

        return generateDailyBusinessSlots(date).stream()
                .filter(slot -> !slot.dateTime().isBefore(currentLocalDateTime))
                .filter(slot -> activeAppointments.stream()
                        .noneMatch(existing -> slot.overlapsWith(existing.getTimeSlot(), SLOT_DURATION)))
                .map(TimeSlot::dateTime)
                .toList();
    }

    public static void ensureNoDoctorConflict(
            TimeSlot candidateSlot,
            UUID excludeAppointmentId,
            List<Appointment> existingDoctorAppointments
    ) {
        Objects.requireNonNull(candidateSlot, "candidateSlot must not be null");
        if (existingDoctorAppointments != null) {
            existingDoctorAppointments.stream()
                    .filter(Appointment::isActive)
                    .filter(existing -> excludeAppointmentId == null
                            || !excludeAppointmentId.equals(existing.getId().value()))
                    .filter(existing -> candidateSlot.overlapsWith(existing.getTimeSlot(), SLOT_DURATION))
                    .findFirst()
                    .ifPresent(existing -> {
                        throw new ConflictException(
                                "DOCTOR_SLOT_CONFLICT",
                                "O médico já possui uma consulta agendada para este horário.",
                                Map.of(
                                        "doctorId", existing.getDoctorId().toString(),
                                        "requestedDateTime", candidateSlot.dateTime().toString(),
                                        "conflictingAppointmentId", existing.getId().toString()
                                )
                        );
                    });
        }
    }
}
