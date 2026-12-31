package br.com.architecthero.scheduling.infrastructure.persistence.repository;

import br.com.architecthero.scheduling.infrastructure.persistence.entity.CareUnitJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CareUnitSpringDataRepository extends JpaRepository<CareUnitJpaEntity, UUID> {

    List<CareUnitJpaEntity> findAllByActiveTrueOrderByNameAsc();

    List<CareUnitJpaEntity> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
}
