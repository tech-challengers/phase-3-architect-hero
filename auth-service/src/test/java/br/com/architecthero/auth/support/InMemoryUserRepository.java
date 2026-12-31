package br.com.architecthero.auth.support;

import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.auth.domain.repository.UserRepository;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryUserRepository implements UserRepository {

    private final Map<UuidId, User> users = new LinkedHashMap<>();

    @Override
    public User save(User user) {
        users.put(user.getId(), user);
        return user;
    }

    @Override
    public Optional<User> findById(UuidId id) {
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public Optional<User> findByEmail(Email email) {
        return users.values().stream().filter(u -> u.getEmail().equals(email)).findFirst();
    }

    @Override
    public boolean existsByEmail(Email email) {
        return findByEmail(email).isPresent();
    }

    @Override
    public boolean existsByEmailAndIdNot(Email email, UuidId id) {
        return users.values().stream().anyMatch(u -> u.getEmail().equals(email) && !u.getId().equals(id));
    }

    @Override
    public List<User> findAll() {
        return new ArrayList<>(users.values());
    }

    @Override
    public void delete(User user) {
        users.remove(user.getId());
    }
}
