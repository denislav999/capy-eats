package capyeats.user.service;

import capyeats.user.model.User;
import capyeats.user.model.UserRole;
import capyeats.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
public class AdminUserService {
    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository userRepository;

    public AdminUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserRepository.Account> listAccounts(UUID adminId) {
        requireActiveAdmin(adminId);
        return userRepository.findAllByOrderByUsernameAsc();
    }

    @Transactional
    public void changeRole(UUID adminId, UUID accountId, UserRole role) {
        if (role != UserRole.USER && role != UserRole.ADMIN) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose the customer or admin role.");
        }
        if (adminId.equals(accountId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot change your own role.");
        }

        List<User> accounts = userRepository.findForRoleChange(List.of(adminId, accountId));
        requireActiveAdmin(adminId);

        User account = accounts.stream()
                .filter(user -> user.getId().equals(accountId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        if (account.getRole() == UserRole.KITCHEN_OWNER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Kitchen owner roles cannot be changed here.");
        }
        account.setRole(role);
    }

    @Transactional
    public void bootstrapAdmin(String username) {
        if (username.isBlank() || userRepository.existsByRoleAndActiveTrue(UserRole.ADMIN)) {
            return;
        }

        User account = userRepository.findForAdminBootstrap(username).orElse(null);
        if (account == null || !account.isActive() || account.getRole() != UserRole.USER) {
            log.warn("Admin bootstrap requires an existing active customer account.");
            return;
        }

        account.setRole(UserRole.ADMIN);
        log.info("Configured customer account promoted to administrator.");
    }

    private void requireActiveAdmin(UUID adminId) {
        if (!userRepository.existsByIdAndRoleAndActiveTrue(adminId, UserRole.ADMIN)) {
            throw new AccessDeniedException("Administrator access required.");
        }
    }
}
