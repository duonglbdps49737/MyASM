package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ChangePasswordForm extends PasswordForm {
    @NotBlank(message = "{account.password.current.required}")
    private String currentPassword;
}
