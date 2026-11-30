package capyeats.config;

import capyeats.user.service.AdminUserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AdminUserService adminUserService;
    private final String username;

    public AdminBootstrap(AdminUserService adminUserService, @Value("${capyeats.admin.username:}") String username) {
        this.adminUserService = adminUserService;
        this.username = username;
    }

    @Override
    public void run(ApplicationArguments args) {
        adminUserService.bootstrapAdmin(username);
    }
}
