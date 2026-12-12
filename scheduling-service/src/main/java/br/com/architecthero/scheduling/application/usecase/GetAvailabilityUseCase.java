package br.com.architecthero.scheduling.application.usecase;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.UseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.security.AuthenticatedUser;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.scheduling.application.command.GetAvailabilityQuery;
import br.com.architecthero.scheduling.application.result.DoctorAvailabilityResult;
import br.com.architecthero.scheduling.domain.model.Appointment;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.policy.SchedulingPolicy;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

public class GetAvailabilityUseCase implements UseCase<GetAvailabilityQuery, List<DoctorAvailabilityResult>> {

    private final DoctorRepositoryPort doctorRepository;
    private final CareUnitRepositoryPort unitRepository;
    private final AppointmentRepositoryPort appointmentRepository;
    private final SecurityContextPort securityContext;
    private final ClockProvider clockProvider;

    public GetAvailabilityUseCase(
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        this.doctorRepository = doctorRepository;
        this.unitRepository = unitRepository;
        this.appointmentRepository = appointmentRepository;
        this.securityContext = securityContext;
        this.clockProvider = clockProvider;
    }

    @Override
    public List<DoctorAvailabilityResult> execute(GetAvailabilityQuery query) {
        AuthenticatedUser currentUser = securityContext.requireCurrentUser();
        currentUser.requireAnyRole(UserRole.MEDICO, UserRole.ENFERMEIRA, UserRole.PACIENTE);

        List<Doctor> activeDoctors = doctorRepository.findByFilters(query.specialty(), query.unitId(), true);
        if (activeDoctors.isEmpty()) {
            return List.of();
        }

        Map<UUID, CareUnit> activeUnits = unitRepository.findAll(true).stream()
                .collect(Collectors.toMap(unit -> unit.getId().value(), Function.identity()));

        LocalDateTime now = clockProvider.localDateTimeNow();
        LocalDateTime dayStart = query.date().atStartOfDay();
        LocalDateTime dayEnd = query.date().plusDays(1).atStartOfDay();

        return activeDoctors.stream()
                .filter(doctor -> activeUnits.containsKey(doctor.getUnitId()))
                .map(doctor -> {
                    CareUnit unit = activeUnits.get(doctor.getUnitId());
                    List<Appointment> appointments = appointmentRepository
                            .findByDoctorAndDateTimeRange(doctor.getId().value(), dayStart, dayEnd);
                    List<LocalDateTime> slots = SchedulingPolicy.filterAvailableSlots(query.date(), appointments, now);
                    return new DoctorAvailabilityResult(
                            doctor.getId().value(),
                            doctor.getName().value(),
                            doctor.getSpecialty(),
                            unit.getId().value(),
                            unit.getName().value(),
                            slots
                    );
                })
                .filter(result -> !result.availableSlots().isEmpty())
                .toList();
    }
}
