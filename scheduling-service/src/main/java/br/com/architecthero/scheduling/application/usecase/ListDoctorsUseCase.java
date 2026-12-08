package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.ListDoctorsQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;

import java.util.List;

public class ListDoctorsUseCase implements UseCase<ListDoctorsQuery, List<DoctorResult>> {

    private final DoctorRepositoryPort doctorRepository;
    private final SecurityContextPort securityContext;

    public ListDoctorsUseCase(
            DoctorRepositoryPort doctorRepository,
            SecurityContextPort securityContext
    ) {
        this.doctorRepository = doctorRepository;
        this.securityContext = securityContext;
    }

    @Override
    public List<DoctorResult> execute(ListDoctorsQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        return doctorRepository.findByFilters(query.specialty(), query.unitId(), query.activeOnly())
                .stream()
                .map(SchedulingResultMapper::toResult)
                .toList();
    }
}
