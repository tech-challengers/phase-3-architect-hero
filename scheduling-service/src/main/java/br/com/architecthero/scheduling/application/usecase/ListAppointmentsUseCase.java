package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.ListAppointmentsQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;

import java.util.List;
import java.util.UUID;

public class ListAppointmentsUseCase implements UseCase<ListAppointmentsQuery, List<AppointmentResult>> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final SecurityContextPort securityContext;

    public ListAppointmentsUseCase(
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext
    ) {
        this.appointmentRepository = appointmentRepository;
        this.securityContext = securityContext;
    }

    @Override
    public List<AppointmentResult> execute(ListAppointmentsQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        UUID effectivePatientId = query.patientId();
        if (currentUser.isPatient()) {
            if (query.patientId() != null && !currentUser.userId().equals(query.patientId())) {
                throw new ForbiddenException("Pacientes só podem listar seus próprios agendamentos.");
            }
            effectivePatientId = currentUser.userId();
        }

        return appointmentRepository.findByFilters(effectivePatientId, query.doctorId(), query.status(), query.date())
                .stream()
                .map(SchedulingResultMapper::toResult)
                .toList();
    }
}
