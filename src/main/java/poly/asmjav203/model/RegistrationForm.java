package poly.asmjav203.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RegistrationForm extends PasswordForm {
    @NotBlank(message = "{auth.register.email.required}")
    @Email(message = "{auth.register.email.invalid}")
    @Size(max = 254, message = "{auth.register.email.max}")
    private String email;

    @NotBlank(message = "{auth.register.name.required}")
    @Size(max = 100, message = "{auth.register.name.max}")
    private String fullName;
}
