package br.com.architecthero.auth.infrastructure.persistence;

import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Implementação JPA da porta {@link UserRepository} do domínio.
 */
@Repository
public class UserRepositoryAdapter implements UserRepository {

    private final SpringDataUserRepository jpaRepository;

    public UserRepositoryAdapter(SpringDataUserRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public User save(User user) {
        jpaRepository.save(UserPersistenceMapper.toEntity(user));
        return user;
    }

    @Override
    public Optional<User> findById(UuidId id) {
        return jpaRepository.findById(id.value()).map(UserPersistenceMapper::toDomain);
    }

    @Override
    public Optional<User> findByEmail(Email email) {
        return jpaRepository.findByEmail(email.value()).map(UserPersistenceMapper::toDomain);
    }

    @Override
    public boolean existsByEmail(Email email) {
        return jpaRepository.existsByEmail(email.value());
    }

    @Override
    public boolean existsByEmailAndIdNot(Email email, UuidId id) {
        return jpaRepository.existsByEmailAndIdNot(email.value(), id.value());
    }

    @Override
    public List<User> findAll() {
        return jpaRepository.findAll(Sort.by("name")).stream()
                .map(UserPersistenceMapper::toDomain)
                .toList();
    }

    @Override
    public void delete(User user) {
        jpaRepository.deleteById(user.getId().value());
    }
}
