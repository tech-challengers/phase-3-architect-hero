package br.com.architecthero.scheduling.infrastructure.web.controller;

import br.com.architecthero.commons.security.RoleConstants;
import br.com.architecthero.scheduling.application.command.CancelAppointmentCommand;
import br.com.architecthero.scheduling.application.command.AppointmentConfirmationCommand;
import br.com.architecthero.scheduling.application.command.GetAppointmentQuery;
import br.com.architecthero.scheduling.application.command.ListAppointmentsQuery;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.application.usecase.CancelAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.CreateAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.GetAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.ListAppointmentsUseCase;
import br.com.architecthero.scheduling.application.usecase.ReceiveAppointmentConfirmationUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateAppointmentUseCase;
import br.com.architecthero.scheduling.infrastructure.web.api.AppointmentsApi;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentConfirmationRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentStatusDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateAppointmentRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateAppointmentRequest;
import br.com.architecthero.scheduling.infrastructure.web.mapper.WebDtoMapper;
import br.com.architecthero.scheduling.infrastructure.security.NotificationServiceAuthenticator;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
public class AppointmentController implements AppointmentsApi {

    private final CreateAppointmentUseCase createAppointmentUseCase;
    private final UpdateAppointmentUseCase updateAppointmentUseCase;
    private final CancelAppointmentUseCase cancelAppointmentUseCase;
    private final ReceiveAppointmentConfirmationUseCase receiveAppointmentConfirmationUseCase;
    private final GetAppointmentUseCase getAppointmentUseCase;
    private final ListAppointmentsUseCase listAppointmentsUseCase;
    private final WebDtoMapper mapper;
    private final NotificationServiceAuthenticator notificationServiceAuthenticator;

    public AppointmentController(
            CreateAppointmentUseCase createAppointmentUseCase,
            UpdateAppointmentUseCase updateAppointmentUseCase,
            CancelAppointmentUseCase cancelAppointmentUseCase,
            ReceiveAppointmentConfirmationUseCase receiveAppointmentConfirmationUseCase,
            GetAppointmentUseCase getAppointmentUseCase,
            ListAppointmentsUseCase listAppointmentsUseCase,
            WebDtoMapper mapper,
            NotificationServiceAuthenticator notificationServiceAuthenticator
    ) {
        this.createAppointmentUseCase = createAppointmentUseCase;
        this.updateAppointmentUseCase = updateAppointmentUseCase;
        this.cancelAppointmentUseCase = cancelAppointmentUseCase;
        this.receiveAppointmentConfirmationUseCase = receiveAppointmentConfirmationUseCase;
        this.getAppointmentUseCase = getAppointmentUseCase;
        this.listAppointmentsUseCase = listAppointmentsUseCase;
        this.mapper = mapper;
        this.notificationServiceAuthenticator = notificationServiceAuthenticator;
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<AppointmentResponse> createAppointment(CreateAppointmentRequest request) {
        AppointmentResult result = createAppointmentUseCase.execute(mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<AppointmentResponse> getAppointmentById(UUID appointmentId) {
        AppointmentResult result = getAppointmentUseCase.execute(new GetAppointmentQuery(appointmentId));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<List<AppointmentResponse>> listAppointments(
            UUID patientId,
            UUID doctorId,
            AppointmentStatusDto status,
            LocalDate date
    ) {
        List<AppointmentResponse> responses = listAppointmentsUseCase
                .execute(new ListAppointmentsQuery(patientId, doctorId, mapper.toDomain(status), date))
                .stream()
                .map(mapper::toResponse)
                .toList();
        return ResponseEntity.ok(responses);
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<AppointmentResponse> updateAppointment(UUID appointmentId, UpdateAppointmentRequest request) {
        AppointmentResult result = updateAppointmentUseCase.execute(mapper.toCommand(appointmentId, request));
        return ResponseEntity.ok(mapper.toResponse(result));
    }

    @Override
    @PreAuthorize("hasAnyRole('" + RoleConstants.MEDICO + "','" + RoleConstants.ENFERMEIRA + "','" + RoleConstants.PACIENTE + "')")
    public ResponseEntity<Void> cancelAppointment(UUID appointmentId) {
        cancelAppointmentUseCase.execute(new CancelAppointmentCommand(appointmentId));
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<AppointmentResponse> receiveAppointmentConfirmation(
            UUID appointmentId,
            String notificationServiceKey,
            AppointmentConfirmationRequest request
    ) {
        notificationServiceAuthenticator.authenticate(notificationServiceKey);
        AppointmentResult result = receiveAppointmentConfirmationUseCase.execute(
                new AppointmentConfirmationCommand(appointmentId, mapper.toDomain(request.getStatus()))
        );
        return ResponseEntity.ok(mapper.toResponse(result));
    }
}
