package br.com.architecthero.scheduling.infrastructure.persistence.repository;

import br.com.architecthero.scheduling.infrastructure.persistence.entity.AppointmentJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface AppointmentSpringDataRepository
        extends JpaRepository<AppointmentJpaEntity, UUID>, JpaSpecificationExecutor<AppointmentJpaEntity> {

    List<AppointmentJpaEntity> findByDoctorIdAndAppointmentDateTimeGreaterThanEqualAndAppointmentDateTimeLessThan(
            UUID doctorId,
            LocalDateTime startInclusive,
            LocalDateTime endExclusive
    );
}
