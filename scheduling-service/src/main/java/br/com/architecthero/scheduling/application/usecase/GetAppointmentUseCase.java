package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.domain.exception.ForbiddenException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.GetAppointmentQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;


public class GetAppointmentUseCase implements UseCase<GetAppointmentQuery, AppointmentResult> {

    private final AppointmentRepositoryPort appointmentRepository;
    private final SecurityContextPort securityContext;

    public GetAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext
    ) {
        this.appointmentRepository = appointmentRepository;
        this.securityContext = securityContext;
    }

    @Override
    public AppointmentResult execute(GetAppointmentQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        Appointment appointment = appointmentRepository.findById(query.appointmentId())
                .orElseThrow(() -> new EntityNotFoundException("Appointment", query.appointmentId()));

        if (currentUser.isPatient() && !currentUser.userId().equals(appointment.getPatientId())) {
            throw new ForbiddenException("Pacientes só podem visualizar seus próprios agendamentos.");
        }

        return SchedulingResultMapper.toResult(appointment);
    }
}
