package poly.asmjav203.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.model.ChangePasswordForm;
import poly.asmjav203.model.ProfileForm;
import poly.asmjav203.service.AccountService;
import poly.asmjav203.service.AccountService.PasswordChangeOutcome;

@Controller
@RequestMapping("/account")
public class AccountProfileController {
    private static final String PROFILE_VIEW = "account/profile";
    private static final String CHANGE_PASSWORD_VIEW = "account/change-password";

    private final AccountService accountService;

    public AccountProfileController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/profile")
    public String profile(Principal principal, Model model) {
        AccountRoleSummary profile = loadRequiredProfile(principal);
        model.addAttribute("accountProfile", profile);
        if (!model.containsAttribute("profileForm")) {
            ProfileForm form = new ProfileForm();
            form.setFullName(profile.getFullName());
            model.addAttribute("profileForm", form);
        }
        return PROFILE_VIEW;
    }

    @PostMapping("/profile")
    public String updateProfile(
            @Valid @ModelAttribute("profileForm") ProfileForm profileForm,
            BindingResult bindingResult,
            Principal principal,
            Model model,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("accountProfile", loadRequiredProfile(principal));
            return PROFILE_VIEW;
        }
        boolean updated = accountService.updateFullName(principal.getName(), profileForm.getFullName());
        if (!updated) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        redirectAttributes.addFlashAttribute("profileUpdated", true);
        return "redirect:/account/profile";
    }

    @GetMapping("/change-password")
    public String changePasswordForm(Model model) {
        if (!model.containsAttribute("changePasswordForm")) {
            model.addAttribute("changePasswordForm", new ChangePasswordForm());
        }
        return CHANGE_PASSWORD_VIEW;
    }

    @PostMapping("/change-password")
    public String changePassword(
            @Valid @ModelAttribute("changePasswordForm") ChangePasswordForm changePasswordForm,
            BindingResult bindingResult,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        AuthController.validatePasswordPair(changePasswordForm, bindingResult);
        if (bindingResult.hasErrors()) {
            return CHANGE_PASSWORD_VIEW;
        }

        PasswordChangeOutcome outcome = accountService.changePassword(
                principal.getName(),
                changePasswordForm.getCurrentPassword(),
                changePasswordForm.getPassword());
        return switch (outcome) {
            case UPDATED -> {
                redirectAttributes.addFlashAttribute("passwordChanged", true);
                yield "redirect:/account/change-password";
            }
            case INVALID_CURRENT_PASSWORD -> {
                bindingResult.rejectValue("currentPassword", "account.password.current.invalid");
                yield CHANGE_PASSWORD_VIEW;
            }
            case SAME_AS_CURRENT -> {
                bindingResult.rejectValue("password", "account.password.sameAsCurrent");
                yield CHANGE_PASSWORD_VIEW;
            }
            case PASSWORD_TOO_LONG -> {
                bindingResult.rejectValue("password", "auth.register.password.bytes");
                yield CHANGE_PASSWORD_VIEW;
            }
            case ACCOUNT_NOT_FOUND -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    private AccountRoleSummary loadRequiredProfile(Principal principal) {
        return accountService.findProfile(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
