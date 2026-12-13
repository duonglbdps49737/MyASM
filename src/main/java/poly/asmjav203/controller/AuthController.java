package poly.asmjav203.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.ForgotPasswordForm;
import poly.asmjav203.model.PasswordForm;
import poly.asmjav203.model.RegistrationForm;
import poly.asmjav203.model.ResetPasswordForm;
import poly.asmjav203.service.AccountService;
import poly.asmjav203.service.PasswordResetService;

@Controller
public class AuthController {
    private static final Logger logger = LoggerFactory.getLogger(AuthController.class);
    private final AccountService accountService;
    private final PasswordResetService passwordResetService;

    public AuthController(AccountService accountService, PasswordResetService passwordResetService) {
        this.accountService = accountService;
        this.passwordResetService = passwordResetService;
    }

    @GetMapping("/login")
    public String login(Principal principal) {
        return principal == null ? "auth/login" : "redirect:/home/index";
    }

    @GetMapping("/register")
    public String register(Model model, Principal principal) {
        if (principal != null) {
            return "redirect:/home/index";
        }
        model.addAttribute("registrationForm", new RegistrationForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String createAccount(
            @Valid @ModelAttribute("registrationForm") RegistrationForm registrationForm,
            BindingResult bindingResult) {
        validatePasswordPair(registrationForm, bindingResult);
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }

        try {
            accountService.register(
                    registrationForm.getEmail(),
                    registrationForm.getFullName(),
                    registrationForm.getPassword());
        } catch (DuplicateKeyException exception) {
            bindingResult.rejectValue("email", "auth.register.email.taken");
            return "auth/register";
        } catch (DataAccessException exception) {
            logger.error("Account registration failed while accessing SQL Server.", exception);
            bindingResult.reject("auth.register.databaseUnavailable");
            return "auth/register";
        }
        return "redirect:/login?registered";
    }

    @GetMapping("/forgot-password")
    public String forgotPasswordForm(Model model, Principal principal) {
        if (principal != null) {
            return "redirect:/home/index";
        }
        if (!model.containsAttribute("forgotPasswordForm")) {
            model.addAttribute("forgotPasswordForm", new ForgotPasswordForm());
        }
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String requestPasswordReset(
            @Valid @ModelAttribute("forgotPasswordForm") ForgotPasswordForm forgotPasswordForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "auth/forgot-password";
        }
        try {
            passwordResetService.requestReset(forgotPasswordForm.getEmail());
        } catch (DataAccessException exception) {
            logger.error("Password reset request failed while accessing database.", exception);
            bindingResult.reject("auth.register.databaseUnavailable");
            return "auth/forgot-password";
        }
        redirectAttributes.addFlashAttribute("resetRequested", true);
        return "redirect:/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetPasswordForm(
            @RequestParam(value = "token", required = false) String token,
            Model model,
            Principal principal) {
        if (principal != null) {
            return "redirect:/home/index";
        }
        boolean valid = passwordResetService.isTokenValid(token);
        model.addAttribute("tokenValid", valid);
        if (valid) {
            ResetPasswordForm form = new ResetPasswordForm();
            form.setToken(token);
            model.addAttribute("resetPasswordForm", form);
        }
        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String resetPassword(
            @Valid @ModelAttribute("resetPasswordForm") ResetPasswordForm resetPasswordForm,
            BindingResult bindingResult,
            Model model) {
        validatePasswordPair(resetPasswordForm, bindingResult);
        if (bindingResult.hasErrors()) {
            model.addAttribute("tokenValid", passwordResetService.isTokenValid(resetPasswordForm.getToken()));
            return "auth/reset-password";
        }

        boolean reset;
        try {
            reset = passwordResetService.resetPassword(resetPasswordForm.getToken(), resetPasswordForm.getPassword());
        } catch (DataAccessException exception) {
            logger.error("Password reset confirmation failed while accessing database.", exception);
            bindingResult.reject("auth.register.databaseUnavailable");
            model.addAttribute("tokenValid", true);
            return "auth/reset-password";
        }
        if (!reset) {
            model.addAttribute("tokenValid", false);
            return "auth/reset-password";
        }
        return "redirect:/login?passwordReset";
    }

    private static void validatePasswordPair(PasswordForm form, BindingResult bindingResult) {
        if (form.getPassword() != null
                && form.getConfirmPassword() != null
                && !form.getPassword().equals(form.getConfirmPassword())) {
            bindingResult.rejectValue("confirmPassword", "auth.register.password.mismatch");
        }
        if (!AccountService.passwordFitsBcrypt(form.getPassword())) {
            bindingResult.rejectValue("password", "auth.register.password.bytes");
        }
    }
}
