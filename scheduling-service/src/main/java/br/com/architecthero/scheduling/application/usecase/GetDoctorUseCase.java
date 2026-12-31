package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.GetDoctorQuery;
import br.com.architecthero.scheduling.application.mapper.SchedulingResultMapper;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;


public class GetDoctorUseCase implements UseCase<GetDoctorQuery, DoctorResult> {

    private final DoctorRepositoryPort doctorRepository;
    private final SecurityContextPort securityContext;

    public GetDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            SecurityContextPort securityContext
    ) {
        this.doctorRepository = doctorRepository;
        this.securityContext = securityContext;
    }

    @Override
    public DoctorResult execute(GetDoctorQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        Doctor doctor = doctorRepository.findById(query.doctorId())
                .orElseThrow(() -> new EntityNotFoundException("Doctor", query.doctorId()));
        return SchedulingResultMapper.toResult(doctor);
    }
}
