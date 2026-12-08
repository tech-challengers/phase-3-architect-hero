package br.com.architecthero.scheduling.infrastructure.web.controller;

import br.com.architecthero.commons.security.RoleConstants;
import br.com.architecthero.scheduling.application.command.DeactivateUnitCommand;
import br.com.architecthero.scheduling.application.command.GetUnitQuery;
import br.com.architecthero.scheduling.application.command.ListUnitsQuery;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.application.usecase.CreateUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.DeactivateUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.GetUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.ListUnitsUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateUnitUseCase;
import br.com.architecthero.scheduling.infrastructure.web.api.UnitsApi;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateUnitRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.UnitResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateUnitRequest;
import br.com.architecthero.scheduling.infrastructure.web.mapper.WebDtoMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class CareUnitController implements UnitsApi {

    private final CreateUnitUseCase createUnitUseCase;
    private final UpdateUnitUseCase updateUnitUseCase;
    private final DeactivateUnitUseCase deactivateUnitUseCase;
    private final GetUnitUseCase getUnitUseCase;
    private final ListUnitsUseCase listUnitsUseCase;
    private final WebDtoMapper mapper;

    public CareUnitController(
            CreateUnitUseCase createUnitUseCase,
            UpdateUnitUseCase updateUnitUseCase,
            DeactivateUnitUseCase deactivateUnitUseCase,
            GetUnitUseCase getUnitUseCase,
            ListUnitsUseCase listUnitsUseCase,
            WebDtoMapper mapper
    ) {
        this.createUnitUseCase = createUnitUseCase;
        this.updateUnitUseCase = updateUnitUseCase;
        this.deactivateUnitUseCase = deactivateUnitUseCase;
        this.getUnitUseCase = getUnitUseCase;
        this.listUnitsUseCase = listUnitsUseCase;
        this.mapper = mapper;
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<UnitResponse> createUnit(CreateUnitRequest request) {
        UnitResult result = createUnitUseCase.execute(mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<UnitResponse> updateUnit(UUID unitId, UpdateUnitRequest request) {
        UnitResult result = updateUnitUseCase.execute(mapper.toCommand(unitId, request));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<Void> deactivateUnit(UUID unitId) {
        deactivateUnitUseCase.execute(new DeactivateUnitCommand(unitId));
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<UnitResponse> getUnitById(UUID unitId) {
        UnitResult result = getUnitUseCase.execute(new GetUnitQuery(unitId));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<List<UnitResponse>> listUnits(Boolean activeOnly) {
        boolean onlyActive = activeOnly == null || activeOnly;
        List<UnitResponse> responses = listUnitsUseCase
                .execute(new ListUnitsQuery(onlyActive))
                .stream()
                .map(mapper::toResponse)
                .toList();
        return ResponseEntity.ok(responses);
    }
}
