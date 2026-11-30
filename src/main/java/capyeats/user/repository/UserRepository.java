package capyeats.user.repository;

import capyeats.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByUsername(String username);

    boolean existsByEmailIgnoreCase(String email);


    Optional<User> findByEmailIgnoreCase(String email);

    List<Username> findUsernamesByIdIn(List<UUID> userIds);

    interface Username {
        UUID getId();
        String getUsername();
    }
}
