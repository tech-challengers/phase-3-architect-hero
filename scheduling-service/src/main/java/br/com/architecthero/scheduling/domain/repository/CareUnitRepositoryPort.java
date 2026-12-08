package br.com.architecthero.scheduling.domain.repository;

import br.com.architecthero.scheduling.domain.model.CareUnit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CareUnitRepositoryPort {

    CareUnit save(CareUnit unit);

    Optional<CareUnit> findById(UUID id);

    List<CareUnit> findAll(boolean activeOnly);

    boolean existsByNameIgnoreCase(String name);
}
