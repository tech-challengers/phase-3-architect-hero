package br.com.architecthero.scheduling.domain.repository;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.scheduling.domain.model.Appointment;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepositoryPort {

    Appointment save(Appointment appointment);

    Optional<Appointment> findById(UUID id);

    List<Appointment> findByDoctorAndDateTimeRange(UUID doctorId, LocalDateTime startInclusive, LocalDateTime endExclusive);

    List<Appointment> findByFilters(UUID patientId, UUID doctorId, AppointmentStatus status, LocalDate date);
}
