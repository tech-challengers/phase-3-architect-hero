package br.com.architecthero.scheduling.infrastructure.web.controller;

import br.com.architecthero.commons.security.RoleConstants;
import br.com.architecthero.scheduling.application.command.DeactivateDoctorCommand;
import br.com.architecthero.scheduling.application.command.GetDoctorQuery;
import br.com.architecthero.scheduling.application.command.ListDoctorsQuery;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.application.usecase.CreateDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.DeactivateDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.GetDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.ListDoctorsUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateDoctorUseCase;
import br.com.architecthero.scheduling.infrastructure.web.api.DoctorsApi;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateDoctorRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.DoctorResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.SpecialtyDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateDoctorRequest;
import br.com.architecthero.scheduling.infrastructure.web.mapper.WebDtoMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class DoctorController implements DoctorsApi {

    private final CreateDoctorUseCase createDoctorUseCase;
    private final UpdateDoctorUseCase updateDoctorUseCase;
    private final DeactivateDoctorUseCase deactivateDoctorUseCase;
    private final GetDoctorUseCase getDoctorUseCase;
    private final ListDoctorsUseCase listDoctorsUseCase;
    private final WebDtoMapper mapper;

    public DoctorController(
            CreateDoctorUseCase createDoctorUseCase,
            UpdateDoctorUseCase updateDoctorUseCase,
            DeactivateDoctorUseCase deactivateDoctorUseCase,
            GetDoctorUseCase getDoctorUseCase,
            ListDoctorsUseCase listDoctorsUseCase,
            WebDtoMapper mapper
    ) {
        this.createDoctorUseCase = createDoctorUseCase;
        this.updateDoctorUseCase = updateDoctorUseCase;
        this.deactivateDoctorUseCase = deactivateDoctorUseCase;
        this.getDoctorUseCase = getDoctorUseCase;
        this.listDoctorsUseCase = listDoctorsUseCase;
        this.mapper = mapper;
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<DoctorResponse> createDoctor(CreateDoctorRequest request) {
        DoctorResult result = createDoctorUseCase.execute(mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<DoctorResponse> updateDoctor(UUID doctorId, UpdateDoctorRequest request) {
        DoctorResult result = updateDoctorUseCase.execute(mapper.toCommand(doctorId, request));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "')")
    public ResponseEntity<Void> deactivateDoctor(UUID doctorId) {
        deactivateDoctorUseCase.execute(new DeactivateDoctorCommand(doctorId));
        return ResponseEntity.noContent().build();
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<DoctorResponse> getDoctorById(UUID doctorId) {
        DoctorResult result = getDoctorUseCase.execute(new GetDoctorQuery(doctorId));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<List<DoctorResponse>> listDoctors(SpecialtyDto specialty, UUID unitId, Boolean activeOnly) {
        boolean onlyActive = activeOnly == null || activeOnly;
        List<DoctorResponse> responses = listDoctorsUseCase
                .execute(new ListDoctorsQuery(mapper.toDomain(specialty), unitId, onlyActive))
                .stream()
                .map(mapper::toResponse)
                .toList();
        return ResponseEntity.ok(responses);
    }
}
