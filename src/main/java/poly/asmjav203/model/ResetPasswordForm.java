package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ResetPasswordForm extends PasswordForm {
    @NotBlank(message = "{auth.reset.token.invalid}")
    private String token;
}
