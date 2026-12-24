package br.com.architecthero.scheduling.infrastructure.config;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.application.EventPublisher;
import br.com.architecthero.commons.security.SecurityContextPort;
import br.com.architecthero.commons.application.TransactionRunnerPort;
import br.com.architecthero.scheduling.application.usecase.CancelAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.CreateAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.CreateDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.CreateUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.DeactivateDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.DeactivateUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.GetAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.GetAvailabilityUseCase;
import br.com.architecthero.scheduling.application.usecase.GetDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.GetUnitUseCase;
import br.com.architecthero.scheduling.application.usecase.ListAppointmentsUseCase;
import br.com.architecthero.scheduling.application.usecase.ListDoctorsUseCase;
import br.com.architecthero.scheduling.application.usecase.ListUnitsUseCase;
import br.com.architecthero.scheduling.application.usecase.ReceiveAppointmentConfirmationUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateAppointmentUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateDoctorUseCase;
import br.com.architecthero.scheduling.application.usecase.UpdateUnitUseCase;
import br.com.architecthero.scheduling.domain.repository.AppointmentRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UseCaseConfig {

    @Bean
    public ClockProvider clockProvider() {
        return ClockProvider.systemDefault();
    }

    @Bean
    public CreateAppointmentUseCase createAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new CreateAppointmentUseCase(
                appointmentRepository,
                doctorRepository,
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public UpdateAppointmentUseCase updateAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new UpdateAppointmentUseCase(
                appointmentRepository,
                doctorRepository,
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public CancelAppointmentUseCase cancelAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new CancelAppointmentUseCase(
                appointmentRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public ReceiveAppointmentConfirmationUseCase receiveAppointmentConfirmationUseCase(
            AppointmentRepositoryPort appointmentRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            ClockProvider clockProvider
    ) {
        return new ReceiveAppointmentConfirmationUseCase(
                appointmentRepository,
                eventPublisher,
                transactionRunner,
                clockProvider
        );
    }

    @Bean
    public GetAppointmentUseCase getAppointmentUseCase(
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext
    ) {
        return new GetAppointmentUseCase(appointmentRepository, securityContext);
    }

    @Bean
    public ListAppointmentsUseCase listAppointmentsUseCase(
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext
    ) {
        return new ListAppointmentsUseCase(appointmentRepository, securityContext);
    }

    @Bean
    public GetAvailabilityUseCase getAvailabilityUseCase(
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            AppointmentRepositoryPort appointmentRepository,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new GetAvailabilityUseCase(
                doctorRepository,
                unitRepository,
                appointmentRepository,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public CreateDoctorUseCase createDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new CreateDoctorUseCase(
                doctorRepository,
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public UpdateDoctorUseCase updateDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new UpdateDoctorUseCase(
                doctorRepository,
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public DeactivateDoctorUseCase deactivateDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new DeactivateDoctorUseCase(
                doctorRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public GetDoctorUseCase getDoctorUseCase(
            DoctorRepositoryPort doctorRepository,
            SecurityContextPort securityContext
    ) {
        return new GetDoctorUseCase(doctorRepository, securityContext);
    }

    @Bean
    public ListDoctorsUseCase listDoctorsUseCase(
            DoctorRepositoryPort doctorRepository,
            SecurityContextPort securityContext
    ) {
        return new ListDoctorsUseCase(doctorRepository, securityContext);
    }

    @Bean
    public CreateUnitUseCase createUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new CreateUnitUseCase(
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public UpdateUnitUseCase updateUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new UpdateUnitUseCase(
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public DeactivateUnitUseCase deactivateUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            EventPublisher eventPublisher,
            TransactionRunnerPort transactionRunner,
            SecurityContextPort securityContext,
            ClockProvider clockProvider
    ) {
        return new DeactivateUnitUseCase(
                unitRepository,
                eventPublisher,
                transactionRunner,
                securityContext,
                clockProvider
        );
    }

    @Bean
    public GetUnitUseCase getUnitUseCase(
            CareUnitRepositoryPort unitRepository,
            SecurityContextPort securityContext
    ) {
        return new GetUnitUseCase(unitRepository, securityContext);
    }

    @Bean
    public ListUnitsUseCase listUnitsUseCase(
            CareUnitRepositoryPort unitRepository,
            SecurityContextPort securityContext
    ) {
        return new ListUnitsUseCase(unitRepository, securityContext);
    }
}
