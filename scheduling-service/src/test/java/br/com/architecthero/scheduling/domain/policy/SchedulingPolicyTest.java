package br.com.architecthero.scheduling.domain.policy;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.ConflictException;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;
import br.com.architecthero.commons.domain.vo.TimeSlot;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.domain.model.Appointment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchedulingPolicyTest {

    @Test
    @DisplayName("Given a weekday When generating daily slots Then returns 20 thirty-minute slots from 08:00 to 17:30")
    void givenWeekdayWhenGeneratingDailySlotsThenReturns20Slots() {
        List<TimeSlot> slots = SchedulingPolicy.generateDailyBusinessSlots(LocalDate.of(2026, 12, 8));
        assertThat(slots).hasSize(20);
        assertThat(slots.getFirst().dateTime().toLocalTime().toString()).isEqualTo("08:00");
        assertThat(slots.getLast().dateTime().toLocalTime().toString()).isEqualTo("17:30");
    }

    @Test
    @DisplayName("Given Saturday or Sunday When generating daily slots Then returns empty list")
    void givenWeekendWhenGeneratingDailySlotsThenReturnsEmptyList() {
        assertThat(SchedulingPolicy.generateDailyBusinessSlots(LocalDate.of(2026, 12, 12))).isEmpty();
        assertThat(SchedulingPolicy.generateDailyBusinessSlots(LocalDate.of(2026, 12, 13))).isEmpty();
    }

    @Test
    @DisplayName("Given existing active and cancelled appointments When filtering available slots Then excludes booked and past slots only")
    void givenAppointmentsWhenFilteringAvailableSlotsThenExcludesBookedAndPast() {
        LocalDate targetDate = LocalDate.of(2026, 12, 7);
        UUID doctorId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();

        Appointment bookedAt14 = reconstituteAppointment(UUID.randomUUID(), doctorId, unitId,
                LocalDateTime.of(2026, 12, 7, 14, 0), AppointmentStatus.AGENDADO);
        Appointment cancelledAt15 = reconstituteAppointment(UUID.randomUUID(), doctorId, unitId,
                LocalDateTime.of(2026, 12, 7, 15, 0), AppointmentStatus.CANCELADO);

        List<LocalDateTime> available = SchedulingPolicy.filterAvailableSlots(
                targetDate,
                List.of(bookedAt14, cancelledAt15),
                TestFixtures.FIXED_NOW_LOCAL // 10:00
        );

        assertThat(available)
                .doesNotContain(LocalDateTime.of(2026, 12, 7, 9, 30))
                .doesNotContain(LocalDateTime.of(2026, 12, 7, 14, 0))
                .contains(LocalDateTime.of(2026, 12, 7, 10, 0))
                .contains(LocalDateTime.of(2026, 12, 7, 15, 0));
    }

    @Test
    @DisplayName("Given overlapping active appointment When checking conflict Then throws ConflictException unless excluded self or cancelled")
    void givenOverlappingAppointmentWhenCheckingConflictThenThrowsUnlessExcluded() {
        UUID existingId = UUID.randomUUID();
        UUID doctorId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        Appointment existing = reconstituteAppointment(existingId, doctorId, unitId,
                LocalDateTime.of(2026, 12, 8, 14, 0), AppointmentStatus.CONFIRMADO);

        TimeSlot overlappingSlot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 15));
        TimeSlot nonOverlappingSlot = new TimeSlot(LocalDateTime.of(2026, 12, 8, 14, 30));

        assertThatThrownBy(() -> SchedulingPolicy.ensureNoDoctorConflict(overlappingSlot, null, List.of(existing)))
                .isInstanceOf(ConflictException.class)
                .extracting("code").isEqualTo("DOCTOR_SLOT_CONFLICT");

        assertThatCode(() -> SchedulingPolicy.ensureNoDoctorConflict(overlappingSlot, existingId, List.of(existing)))
                .doesNotThrowAnyException();
        assertThatCode(() -> SchedulingPolicy.ensureNoDoctorConflict(nonOverlappingSlot, null, List.of(existing)))
                .doesNotThrowAnyException();
    }

    private Appointment reconstituteAppointment(
            UUID id,
            UUID doctorId,
            UUID unitId,
            LocalDateTime dateTime,
            AppointmentStatus status
    ) {
        return Appointment.reconstitute(
                id,
                new TimeSlot(dateTime),
                status,
                doctorId,
                "Dr. Teste",
                Specialty.CARDIOLOGIA,
                unitId,
                "Unidade Paulista",
                new Email("contato@paulista.med.br"),
                TestFixtures.sampleAddress(),
                UUID.randomUUID(),
                "Paciente Teste",
                new Email("paciente@email.com"),
                new PhoneNumber("11999998888"),
                new FullName("Paciente Teste"),
                List.of(),
                TestFixtures.FIXED_NOW_INSTANT,
                TestFixtures.FIXED_NOW_INSTANT
        );
    }
}
