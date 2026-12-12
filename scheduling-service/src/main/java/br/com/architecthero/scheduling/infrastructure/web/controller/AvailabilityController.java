package br.com.architecthero.scheduling.infrastructure.web.controller;

import br.com.architecthero.commons.security.RoleConstants;
import br.com.architecthero.scheduling.application.command.GetAvailabilityQuery;
import br.com.architecthero.scheduling.application.usecase.GetAvailabilityUseCase;
import br.com.architecthero.scheduling.infrastructure.web.api.AvailabilityApi;
import br.com.architecthero.scheduling.infrastructure.web.dto.DoctorAvailabilityResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.SpecialtyDto;
import br.com.architecthero.scheduling.infrastructure.web.mapper.WebDtoMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
public class AvailabilityController implements AvailabilityApi {

    private final GetAvailabilityUseCase getAvailabilityUseCase;
    private final WebDtoMapper mapper;

    public AvailabilityController(GetAvailabilityUseCase getAvailabilityUseCase, WebDtoMapper mapper) {
        this.getAvailabilityUseCase = getAvailabilityUseCase;
        this.mapper = mapper;
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<List<DoctorAvailabilityResponse>> getAvailableDoctorsAndSlots(
            LocalDate date,
            SpecialtyDto specialty,
            UUID unitId
    ) {
        List<DoctorAvailabilityResponse> responses = getAvailabilityUseCase
                .execute(new GetAvailabilityQuery(date, mapper.toDomain(specialty), unitId))
                .stream()
                .map(mapper::toResponse)
                .toList();
        return ResponseEntity.ok(responses);
    }
}
