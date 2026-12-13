package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ProfileForm {
    @NotBlank(message = "{auth.register.name.required}")
    @Size(max = 100, message = "{auth.register.name.max}")
    private String fullName;
}
