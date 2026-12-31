package br.com.architecthero.auth.infrastructure.persistence;

import br.com.architecthero.auth.domain.model.PasswordHash;
import br.com.architecthero.auth.domain.model.User;
import br.com.architecthero.commons.domain.model.UuidId;
import br.com.architecthero.commons.domain.vo.Email;
import br.com.architecthero.commons.domain.vo.FullName;
import br.com.architecthero.commons.domain.vo.PhoneNumber;

final class UserPersistenceMapper {

    private UserPersistenceMapper() {
    }

    static UserJpaEntity toEntity(User user) {
        return new UserJpaEntity(
                user.getId().value(),
                user.getName().value(),
                user.getEmail().value(),
                user.getPasswordHash().value(),
                user.getRole(),
                user.getBirthDate(),
                user.getMaritalStatus(),
                user.getPhone().value(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    static User toDomain(UserJpaEntity entity) {
        return User.restore(
                new UuidId(entity.getId()),
                new FullName(entity.getName()),
                new Email(entity.getEmail()),
                new PasswordHash(entity.getPasswordHash()),
                entity.getRole(),
                entity.getBirthDate(),
                entity.getMaritalStatus(),
                new PhoneNumber(entity.getPhone()),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
