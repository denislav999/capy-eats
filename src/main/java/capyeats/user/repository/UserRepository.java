package capyeats.user.repository;

import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    List<Account> findAllByOrderByUsernameAsc();

    boolean existsByIdAndRoleAndActiveTrue(UUID id, UserRole role);

    boolean existsByRoleAndActiveTrue(UserRole role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id in :ids order by u.id")
    List<User> findForRoleChange(@Param("ids") List<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.username = :username")
    Optional<User> findForAdminBootstrap(@Param("username") String username);

    interface Username {
        UUID getId();
        String getUsername();
    }

    interface Account extends Username {
        UserRole getRole();
    }
}
