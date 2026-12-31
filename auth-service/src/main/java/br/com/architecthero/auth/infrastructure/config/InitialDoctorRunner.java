package br.com.architecthero.auth.infrastructure.config;

import br.com.architecthero.auth.application.dto.RegisterUserCommand;
import br.com.architecthero.auth.application.usecase.EnsureInitialDoctorUseCase;
import br.com.architecthero.commons.domain.enums.MaritalStatus;
import br.com.architecthero.commons.domain.enums.UserRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Cria o primeiro MEDICO ao subir a aplicação, se ainda não existir.
 * Sem ele não seria possível cadastrar outros médicos e enfermeiras.
 */
@Component
public class InitialDoctorRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialDoctorRunner.class);

    private final InitialDoctorProperties properties;
    private final EnsureInitialDoctorUseCase ensureInitialDoctorUseCase;

    public InitialDoctorRunner(InitialDoctorProperties properties,
                               EnsureInitialDoctorUseCase ensureInitialDoctorUseCase) {
        this.properties = properties;
        this.ensureInitialDoctorUseCase = ensureInitialDoctorUseCase;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        ensureInitialDoctorUseCase.execute(new RegisterUserCommand(
                properties.name(),
                properties.email(),
                properties.password(),
                UserRole.MEDICO,
                LocalDate.of(1980, 1, 1),
                MaritalStatus.SOLTEIRO,
                properties.phone()
        ));
        log.info("Initial MEDICO user ensured: {}", properties.email());
    }
}
