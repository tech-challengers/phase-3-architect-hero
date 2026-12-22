package br.com.architecthero.scheduling.infrastructure.persistence.repository;

import br.com.architecthero.scheduling.infrastructure.persistence.entity.DoctorJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface DoctorSpringDataRepository
        extends JpaRepository<DoctorJpaEntity, UUID>, JpaSpecificationExecutor<DoctorJpaEntity> {

    boolean existsByCrmIgnoreCase(String crm);

    boolean existsByUserId(UUID userId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select doctor from DoctorJpaEntity doctor where doctor.id = :id")
    java.util.Optional<DoctorJpaEntity> findByIdForScheduling(@Param("id") UUID id);
}
