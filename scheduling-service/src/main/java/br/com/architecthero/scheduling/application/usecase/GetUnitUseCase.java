package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.GetUnitQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;


public class GetUnitUseCase implements UseCase<GetUnitQuery, UnitResult> {

    private final CareUnitRepositoryPort unitRepository;
    private final SecurityContextPort securityContext;

    public GetUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            SecurityContextPort securityContext
    ) {
        this.unitRepository = unitRepository;
        this.securityContext = securityContext;
    }

    @Override
    public UnitResult execute(GetUnitQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        CareUnit unit = unitRepository.findById(query.unitId())
                .orElseThrow(() -> new EntityNotFoundException("CareUnit", query.unitId()));
        return SchedulingResultMapper.toResult(unit);
    }
}
