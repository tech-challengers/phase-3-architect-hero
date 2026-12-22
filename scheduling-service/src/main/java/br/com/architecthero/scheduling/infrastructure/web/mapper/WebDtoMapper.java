package br.com.architecthero.scheduling.infrastructure.web.mapper;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.commons.domain.exception.ValidationException;
import br.com.architecthero.commons.domain.vo.Address;
import br.com.architecthero.commons.domain.vo.ExamResult;
import br.com.architecthero.scheduling.application.command.CreateAppointmentCommand;
import br.com.architecthero.scheduling.application.command.CreateDoctorCommand;
import br.com.architecthero.scheduling.application.command.CreateUnitCommand;
import br.com.architecthero.scheduling.application.command.UpdateAppointmentCommand;
import br.com.architecthero.scheduling.application.command.UpdateDoctorCommand;
import br.com.architecthero.scheduling.application.command.UpdateUnitCommand;
import br.com.architecthero.scheduling.application.result.AppointmentResult;
import br.com.architecthero.scheduling.application.result.DoctorAvailabilityResult;
import br.com.architecthero.scheduling.application.result.DoctorResult;
import br.com.architecthero.scheduling.application.result.UnitResult;
import br.com.architecthero.scheduling.infrastructure.web.dto.AddressDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentConfirmationStatusDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.AppointmentStatusDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateAppointmentRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateDoctorRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.CreateUnitRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.DoctorAvailabilityResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.DoctorResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.ExamResultDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.SpecialtyDto;
import br.com.architecthero.scheduling.infrastructure.web.dto.UnitResponse;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateAppointmentRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateDoctorRequest;
import br.com.architecthero.scheduling.infrastructure.web.dto.UpdateUnitRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Component
public class WebDtoMapper {

    private final ZoneId zoneId;

    public WebDtoMapper(ClockProvider clockProvider) {
        this.zoneId = clockProvider.zoneId();
    }

    public CreateAppointmentCommand toCommand(CreateAppointmentRequest request) {
        return new CreateAppointmentCommand(
                request.getDoctorId(),
                toDomain(request.getSpecialty()),
                request.getUnitId(),
                toLocalDateTime(request.getAppointmentDateTime()),
                request.getPatientId(),
                request.getPatientEmail(),
                request.getPatientPhone(),
                request.getBeneficiaryName(),
                toDomainExams(request.getExams())
        );
    }

    public UpdateAppointmentCommand toCommand(UUID appointmentId, UpdateAppointmentRequest request) {
        return new UpdateAppointmentCommand(
                appointmentId,
                toLocalDateTime(request.getAppointmentDateTime()),
                toDomain(request.getStatus()),
                request.getExams() == null ? null : toDomainExams(request.getExams())
        );
    }

    public CreateDoctorCommand toCommand(CreateDoctorRequest request) {
        return new CreateDoctorCommand(
                request.getUserId(),
                request.getName(),
                request.getEmail(),
                request.getPhone(),
                request.getCrm(),
                toDomain(request.getSpecialty()),
                request.getUnitId()
        );
    }

    public UpdateDoctorCommand toCommand(UUID doctorId, UpdateDoctorRequest request) {
        return new UpdateDoctorCommand(
                doctorId,
                request.getName(),
                request.getEmail(),
                request.getPhone(),
                toDomain(request.getSpecialty()),
                request.getUnitId(),
                Boolean.TRUE.equals(request.getActive())
        );
    }

    public CreateUnitCommand toCommand(CreateUnitRequest request) {
        return new CreateUnitCommand(
                request.getName(),
                request.getContactEmail(),
                request.getPhone(),
                toDomain(request.getAddress())
        );
    }

    public UpdateUnitCommand toCommand(UUID unitId, UpdateUnitRequest request) {
        return new UpdateUnitCommand(
                unitId,
                request.getName(),
                request.getContactEmail(),
                request.getPhone(),
                toDomain(request.getAddress()),
                Boolean.TRUE.equals(request.getActive())
        );
    }

    public AppointmentResponse toResponse(AppointmentResult result) {
        AppointmentResponse response = new AppointmentResponse();
        response.setId(result.id());
        response.setAppointmentDateTime(toOffsetDateTime(result.appointmentDateTime()));
        response.setStatus(toDto(result.status()));
        response.setDoctorId(result.doctorId());
        response.setDoctorName(result.doctorName());
        response.setSpecialty(toDto(result.specialty()));
        response.setUnitId(result.unitId());
        response.setUnitName(result.unitName());
        response.setUnitContactEmail(result.unitContactEmail());
        response.setUnitAddress(toDto(result.unitAddress()));
        response.setPatientId(result.patientId());
        response.setPatientEmail(result.patientEmail());
        response.setPatientPhone(result.patientPhone());
        response.setBeneficiaryName(result.beneficiaryName());
        response.setExams(toDtoExams(result.exams()));
        return response;
    }

    public DoctorAvailabilityResponse toResponse(DoctorAvailabilityResult result) {
        DoctorAvailabilityResponse response = new DoctorAvailabilityResponse();
        response.setDoctorId(result.doctorId());
        response.setDoctorName(result.doctorName());
        response.setSpecialty(toDto(result.specialty()));
        response.setUnitId(result.unitId());
        response.setUnitName(result.unitName());
        response.setAvailableSlots(result.availableSlots().stream().map(this::toOffsetDateTime).toList());
        return response;
    }

    public DoctorResponse toResponse(DoctorResult result) {
        DoctorResponse response = new DoctorResponse();
        response.setId(result.id());
        response.setUserId(result.userId());
        response.setName(result.name());
        response.setEmail(result.email());
        response.setPhone(result.phone());
        response.setCrm(result.crm());
        response.setSpecialty(toDto(result.specialty()));
        response.setUnitId(result.unitId());
        response.setActive(result.active());
        return response;
    }

    public UnitResponse toResponse(UnitResult result) {
        UnitResponse response = new UnitResponse();
        response.setId(result.id());
        response.setName(result.name());
        response.setContactEmail(result.contactEmail());
        response.setPhone(result.phone());
        response.setAddress(toDto(result.address()));
        response.setActive(result.active());
        return response;
    }

    public Specialty toDomain(SpecialtyDto dto) {
        return dto == null ? null : Specialty.valueOf(dto.name());
    }

    public AppointmentStatus toDomain(AppointmentStatusDto dto) {
        return dto == null ? null : AppointmentStatus.valueOf(dto.name());
    }

    public AppointmentStatus toDomain(AppointmentConfirmationStatusDto dto) {
        return dto == null ? null : AppointmentStatus.valueOf(dto.name());
    }

    public Address toDomain(AddressDto dto) {
        BrazilianState state;
        try {
            state = BrazilianState.valueOf(dto.getState().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ValidationException("INVALID_STATE", "Invalid Brazilian UF state: " + dto.getState());
        }
        return new Address(
                dto.getStreet(),
                dto.getNumber(),
                dto.getComplement(),
                dto.getNeighborhood(),
                dto.getCity(),
                state,
                dto.getZipCode()
        );
    }

    public AddressDto toDto(Address address) {
        AddressDto dto = new AddressDto();
        dto.setStreet(address.street());
        dto.setNumber(address.number());
        dto.setComplement(address.complement());
        dto.setNeighborhood(address.neighborhood());
        dto.setCity(address.city());
        dto.setState(address.state().name());
        dto.setZipCode(address.zipCode());
        return dto;
    }

    private List<ExamResult> toDomainExams(List<ExamResultDto> dtos) {
        if (dtos == null || dtos.isEmpty()) {
            return List.of();
        }
        return dtos.stream()
                .map(dto -> new ExamResult(
                        dto.getExamName(),
                        dto.getResult(),
                        toLocalDateTime(dto.getPerformedAt()),
                        dto.getNotes()
                ))
                .toList();
    }

    private List<ExamResultDto> toDtoExams(List<ExamResult> exams) {
        if (exams == null || exams.isEmpty()) {
            return List.of();
        }
        return exams.stream()
                .map(exam -> {
                    ExamResultDto dto = new ExamResultDto();
                    dto.setExamName(exam.examName());
                    dto.setResult(exam.result());
                    dto.setPerformedAt(toOffsetDateTime(exam.performedAt()));
                    dto.setNotes(exam.notes());
                    return dto;
                })
                .toList();
    }

    private SpecialtyDto toDto(Specialty specialty) {
        return SpecialtyDto.valueOf(specialty.name());
    }

    private AppointmentStatusDto toDto(AppointmentStatus status) {
        return AppointmentStatusDto.valueOf(status.name());
    }

    private LocalDateTime toLocalDateTime(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(zoneId).toLocalDateTime();
    }

    private OffsetDateTime toOffsetDateTime(LocalDateTime dateTime) {
        return dateTime.atZone(zoneId).toOffsetDateTime();
    }
}
