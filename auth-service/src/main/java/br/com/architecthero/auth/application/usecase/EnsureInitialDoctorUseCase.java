package br.com.architecthero.auth.application.usecase;

import br.com.architecthero.auth.application.dto.RegisterUserCommand;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.application.CommandUseCase;
import br.com.architecthero.commons.domain.enums.UserRole;
import br.com.architecthero.commons.domain.vo.Email;

/**
 * Garante que exista um primeiro MEDICO no sistema, para que seja possível cadastrar
 * outros médicos e enfermeiras (sem ele, só pacientes conseguiriam se cadastrar).
 * Não faz nada se o e-mail já existir.
 */
public class EnsureInitialDoctorUseCase implements CommandUseCase<RegisterUserCommand> {

    private final RegisterUserUseCase registerUserUseCase;
    private final UserRepository userRepository;

    public EnsureInitialDoctorUseCase(RegisterUserUseCase registerUserUseCase, UserRepository userRepository) {
        this.registerUserUseCase = registerUserUseCase;
        this.userRepository = userRepository;
    }

    @Override
    public void execute(RegisterUserCommand command) {
        if (command.role() != UserRole.MEDICO) {
            throw new IllegalArgumentException("Initial user must be a MEDICO");
        }
        if (userRepository.existsByEmail(new Email(command.email()))) {
            return;
        }
        registerUserUseCase.registerWithoutPermissionCheck(command);
    }
}
