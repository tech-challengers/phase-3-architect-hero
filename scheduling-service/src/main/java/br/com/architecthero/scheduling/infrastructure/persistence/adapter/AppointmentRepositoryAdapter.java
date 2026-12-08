package br.com.architecthero.scheduling.infrastructure.persistence.adapter;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.AppointmentJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.AppointmentSpringDataRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AppointmentRepositoryAdapter implements AppointmentRepositoryPort {

    private final AppointmentSpringDataRepository jpaRepository;

    public AppointmentRepositoryAdapter(AppointmentSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Appointment save(Appointment appointment) {
        AppointmentJpaEntity saved = jpaRepository.save(PersistenceMapper.toEntity(appointment));
        return PersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Appointment> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public List<Appointment> findByDoctorAndDateTimeRange(
            UUID doctorId,
            LocalDateTime startInclusive,
            LocalDateTime endExclusive
    ) {
        return jpaRepository
                .findByDoctorIdAndAppointmentDateTimeGreaterThanEqualAndAppointmentDateTimeLessThan(
                        doctorId, startInclusive, endExclusive
                )
                .stream()
                .map(PersistenceMapper::toDomain)
                .toList();
    }

    @Override
    public List<Appointment> findByFilters(
            UUID patientId,
            UUID doctorId,
            AppointmentStatus status,
            LocalDate date
    ) {
        Specification<AppointmentJpaEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (patientId != null) {
                predicates.add(cb.equal(root.get("patientId"), patientId));
            }
            if (doctorId != null) {
                predicates.add(cb.equal(root.get("doctorId"), doctorId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (date != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("appointmentDateTime"), date.atStartOfDay()));
                predicates.add(cb.lessThan(root.get("appointmentDateTime"), date.plusDays(1).atStartOfDay()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return jpaRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "appointmentDateTime"))
                .stream()
                .map(PersistenceMapper::toDomain)
                .toList();
    }
}
