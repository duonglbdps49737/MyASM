package poly.asmjav203.controller;

import java.security.Principal;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.service.AdminAccountService;
import poly.asmjav203.service.AdminAccountService.RoleUpdateOutcome;

@Controller
@RequestMapping("/admin/accounts")
public class AdminAccountController {
    private final AdminAccountService adminAccountService;

    public AdminAccountController(AdminAccountService adminAccountService) {
        this.adminAccountService = adminAccountService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword, Model model) {
        String cleanKeyword = keyword == null ? "" : keyword.trim();
        model.addAttribute("accounts", adminAccountService.findAll(cleanKeyword));
        model.addAttribute("availableRoles", adminAccountService.findAllRoleCodes());
        model.addAttribute("keyword", cleanKeyword);
        return "admin/accounts/list";
    }

    @PostMapping("/{id}/roles")
    public String updateRoles(
            @PathVariable long id,
            @RequestParam(value = "roles", required = false) Set<String> roles,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        RoleUpdateOutcome outcome = adminAccountService.updateRoles(
                id,
                roles == null ? Set.of() : roles,
                principal.getName());
        if (outcome == RoleUpdateOutcome.UPDATED) {
            redirectAttributes.addFlashAttribute("accountRoleUpdated", true);
        } else {
            redirectAttributes.addFlashAttribute("accountRoleErrorKey", errorKeyFor(outcome));
        }
        return "redirect:/admin/accounts";
    }

    private String errorKeyFor(RoleUpdateOutcome outcome) {
        return switch (outcome) {
            case EMPTY_ROLES -> "admin.accounts.error.emptyRoles";
            case INVALID_ROLES -> "admin.accounts.error.invalidRoles";
            case ACCOUNT_NOT_FOUND -> "admin.accounts.error.notFound";
            case CANNOT_REVOKE_OWN_ADMIN -> "admin.accounts.error.selfDemotion";
            case CANNOT_REVOKE_LAST_ADMIN -> "admin.accounts.error.lastAdmin";
            case UPDATED -> "";
        };
    }
}
