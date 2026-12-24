package br.com.architecthero.scheduling.infrastructure.persistence.adapter;

import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.DoctorJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.DoctorSpringDataRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DoctorRepositoryAdapter implements DoctorRepositoryPort {

    private final DoctorSpringDataRepository jpaRepository;

    public DoctorRepositoryAdapter(DoctorSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Doctor save(Doctor doctor) {
        DoctorJpaEntity saved = jpaRepository.save(PersistenceMapper.toEntity(doctor));
        return PersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<Doctor> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public Optional<Doctor> findByIdForScheduling(UUID id) {
        return jpaRepository.findByIdForScheduling(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public List<Doctor> findByFilters(Specialty specialty, UUID unitId, boolean activeOnly) {
        Specification<DoctorJpaEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (specialty != null) {
                predicates.add(cb.equal(root.get("specialty"), specialty));
            }
            if (unitId != null) {
                predicates.add(cb.equal(root.get("unitId"), unitId));
            }
            if (activeOnly) {
                predicates.add(cb.isTrue(root.get("active")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return jpaRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(PersistenceMapper::toDomain)
                .toList();
    }

    @Override
    public boolean existsByCrmIgnoreCase(String crm) {
        return jpaRepository.existsByCrmIgnoreCase(crm);
    }

    @Override
    public boolean existsByUserId(UUID userId) {
        return jpaRepository.existsByUserId(userId);
    }

    @Override
    public boolean existsByEmailIgnoreCase(String email) {
        return jpaRepository.existsByEmailIgnoreCase(email);
    }

    @Override
    public boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID excludeId) {
        return jpaRepository.existsByEmailIgnoreCaseAndIdNot(email, excludeId);
    }
}
