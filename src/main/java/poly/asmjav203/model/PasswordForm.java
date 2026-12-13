package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Shared password + confirmation fields used by registration and password reset forms. */
@Getter
@Setter
@NoArgsConstructor
public abstract class PasswordForm {
    @NotBlank(message = "{auth.register.password.required}")
    @Size(min = 8, max = 72, message = "{auth.register.password.size}")
    private String password;

    @NotBlank(message = "{auth.register.confirmPassword.required}")
    @Size(min = 8, max = 72, message = "{auth.register.password.size}")
    private String confirmPassword;
}
