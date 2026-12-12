package br.com.architecthero.scheduling.infrastructure.outbox;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.domain.enums.Specialty;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.application.command.CreateAppointmentCommand;
import br.com.architecthero.scheduling.application.usecase.CreateAppointmentUseCase;
import br.com.architecthero.scheduling.domain.model.CareUnit;
import br.com.architecthero.scheduling.domain.model.Doctor;
import br.com.architecthero.scheduling.domain.repository.CareUnitRepositoryPort;
import br.com.architecthero.scheduling.domain.repository.DoctorRepositoryPort;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.AppointmentSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.DoctorSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.OutboxEventSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.CareUnitSpringDataRepository;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@SpringBootTest
@ActiveProfiles("test")
class TransactionalOutboxAtomicityIntegrationTest {

    @TestConfiguration
    static class FixedClockTestConfig {
        @Bean
        @Primary
        ClockProvider testClockProvider() {
            return TestFixtures.fixedClock();
        }
    }

    @Autowired
    private CreateAppointmentUseCase createAppointmentUseCase;
    @Autowired
    private CareUnitRepositoryPort unitRepositoryPort;
    @Autowired
    private DoctorRepositoryPort doctorRepositoryPort;
    @Autowired
    private AppointmentSpringDataRepository appointmentSpringDataRepository;
    @Autowired
    private DoctorSpringDataRepository doctorSpringDataRepository;
    @Autowired
    private CareUnitSpringDataRepository unitSpringDataRepository;
    @Autowired
    private DataSource dataSource;

    @MockitoSpyBean
    private OutboxEventSpringDataRepository outboxEventSpringDataRepository;

    @BeforeEach
    void setUp() {
        reset(outboxEventSpringDataRepository);
        outboxEventSpringDataRepository.deleteAll();
        appointmentSpringDataRepository.deleteAll();
        doctorSpringDataRepository.deleteAll();
        unitSpringDataRepository.deleteAll();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Given failure persisting outbox event When creating appointment Then rolls back entire transaction atomically")
    void givenOutboxWriteFailureWhenCreatingAppointmentThenRollsBackEntireTransaction() {
        CareUnit unit = unitRepositoryPort.save(TestFixtures.sampleUnit());
        Doctor doctor = doctorRepositoryPort.save(TestFixtures.sampleDoctor(unit.getId().value()));

        var nurse = TestFixtures.nurseUser();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        nurse, null, List.of(new SimpleGrantedAuthority(nurse.role().authority()))
                )
        );

        doThrow(new RuntimeException("Simulated Outbox database constraint/IO failure"))
                .when(outboxEventSpringDataRepository).save(any());

        CreateAppointmentCommand command = new CreateAppointmentCommand(
                doctor.getId().value(),
                Specialty.CARDIOLOGIA,
                unit.getId().value(),
                LocalDateTime.of(2026, 12, 8, 14, 30),
                UUID.randomUUID(),
                "paciente@email.com",
                "11999998888",
                "Paciente Rollback",
                List.of()
        );

        assertThatThrownBy(() -> createAppointmentUseCase.execute(command))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Simulated Outbox database constraint/IO failure");

        // Neither the appointment nor the outbox event may remain committed
        assertThat(appointmentSpringDataRepository.count()).isZero();
        assertThat(outboxEventSpringDataRepository.count()).isZero();
    }

    @Test
    @DisplayName("Given already migrated database When a subsequent service runs Liquibase Then preConditions skip existing tables safely")
    void givenExistingTablesWhenRunningLiquibaseAgainThenPreConditionsSkipSafely() {
        SpringLiquibase secondServiceLiquibase = new SpringLiquibase();
        secondServiceLiquibase.setDataSource(dataSource);
        secondServiceLiquibase.setChangeLog("classpath:db/changelog/db.changelog-master.yaml");

        assertThatCode(secondServiceLiquibase::afterPropertiesSet).doesNotThrowAnyException();
    }
}
