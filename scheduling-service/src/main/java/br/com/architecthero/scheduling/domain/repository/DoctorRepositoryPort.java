package br.com.architecthero.scheduling.domain.repository;

import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.scheduling.domain.model.Doctor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DoctorRepositoryPort {

    Doctor save(Doctor doctor);

    Optional<Doctor> findById(UUID id);

    Optional<Doctor> findByIdForScheduling(UUID id);

    List<Doctor> findByFilters(Specialty specialty, UUID unitId, boolean activeOnly);

    boolean existsByUserId(UUID userId);

    boolean existsByCrmIgnoreCase(String crm);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, UUID excludeId);
}
