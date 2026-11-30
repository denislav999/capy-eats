package capyeats.web;

import capyeats.security.UserData;
import capyeats.user.model.UserRole;
import capyeats.user.service.AdminUserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {
    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @GetMapping
    public String users(@AuthenticationPrincipal UserData admin, Model model) {
        model.addAttribute("accounts", adminUserService.listAccounts(admin.getUserId()));
        model.addAttribute("adminId", admin.getUserId());
        model.addAttribute("activePage", "admin-users");
        return "admin-users";
    }

    @PostMapping("/{id}/role")
    public String changeRole(@AuthenticationPrincipal UserData admin, @PathVariable("id") UUID accountId,
                             @RequestParam("role") UserRole role, RedirectAttributes redirectAttributes) {
        adminUserService.changeRole(admin.getUserId(), accountId, role);
        redirectAttributes.addFlashAttribute("roleMessage", "Role updated. The account’s new role takes effect at its next sign-in.");
        return "redirect:/admin/users";
    }
}
