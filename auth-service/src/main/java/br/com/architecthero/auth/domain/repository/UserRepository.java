package br.com.architecthero.auth.domain.repository;

import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;

import java.util.List;
import java.util.Optional;

/**
 * Porta de repositório do agregado {@link User}. Implementada na camada de infraestrutura (JPA).
 */
public interface UserRepository {

    User save(User user);

    Optional<User> findById(UuidId id);

    Optional<User> findByEmail(Email email);

    boolean existsByEmail(Email email);

    boolean existsByEmailAndIdNot(Email email, UuidId id);

    List<User> findAll();

    void delete(User user);
}
