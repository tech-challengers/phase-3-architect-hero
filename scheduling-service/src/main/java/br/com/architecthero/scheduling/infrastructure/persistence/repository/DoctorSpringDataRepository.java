package br.com.architecthero.scheduling.infrastructure.persistence.repository;

import br.com.architecthero.scheduling.infrastructure.persistence.entity.DoctorJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface DoctorSpringDataRepository
        extends JpaRepository<DoctorJpaEntity, UUID>, JpaSpecificationExecutor<DoctorJpaEntity> {

    boolean existsByCrmIgnoreCase(String crm);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID id);
}
