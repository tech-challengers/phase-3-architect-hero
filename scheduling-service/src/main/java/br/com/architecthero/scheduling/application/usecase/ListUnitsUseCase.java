package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.ListUnitsQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;

import java.util.List;

public class ListUnitsUseCase implements UseCase<ListUnitsQuery, List<UnitResult>> {

    private final CareUnitRepositoryPort unitRepository;
    private final SecurityContextPort securityContext;

    public ListUnitsUseCase(
            CareUnitRepositoryPort unitRepository,
            SecurityContextPort securityContext
    ) {
        this.unitRepository = unitRepository;
        this.securityContext = securityContext;
    }

    @Override
    public List<UnitResult> execute(ListUnitsQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        return unitRepository.findAll(query.activeOnly())
                .stream()
                .map(SchedulingResultMapper::toResult)
                .toList();
    }
}
