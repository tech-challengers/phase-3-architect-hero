package br.com.architecthero.scheduling.infrastructure.persistence.adapter;

import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.CareUnitJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.mapper.PersistenceMapper;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.CareUnitSpringDataRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class CareUnitRepositoryAdapter implements CareUnitRepositoryPort {

    private final CareUnitSpringDataRepository jpaRepository;

    public CareUnitRepositoryAdapter(CareUnitSpringDataRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public CareUnit save(CareUnit unit) {
        UUID existingAddressId = jpaRepository.findById(unit.getId().value())
                .map(existing -> existing.getAddress().getId())
                .orElse(null);
        CareUnitJpaEntity entity = PersistenceMapper.toEntity(unit, existingAddressId);
        CareUnitJpaEntity saved = jpaRepository.save(entity);
        return PersistenceMapper.toDomain(saved);
    }

    @Override
    public Optional<CareUnit> findById(UUID id) {
        return jpaRepository.findById(id).map(PersistenceMapper::toDomain);
    }

    @Override
    public List<CareUnit> findAll(boolean activeOnly) {
        List<CareUnitJpaEntity> entities = activeOnly
                ? jpaRepository.findAllByActiveTrueOrderByNameAsc()
                : jpaRepository.findAllByOrderByNameAsc();
        return entities.stream().map(PersistenceMapper::toDomain).toList();
    }

    @Override
    public boolean existsByNameIgnoreCase(String name) {
        return jpaRepository.existsByNameIgnoreCase(name);
    }
}
