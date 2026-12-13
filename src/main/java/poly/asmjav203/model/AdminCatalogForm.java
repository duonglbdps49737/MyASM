package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Common identity, unique code and active flag shared by all admin catalog forms. */
@Getter
@Setter
@NoArgsConstructor
public abstract class AdminCatalogForm {
    private Integer id;

    @NotBlank(message = "{admin.catalog.code.required}")
    @Size(max = 50, message = "{admin.catalog.code.max}")
    @Pattern(regexp = "^[a-z0-9-]+$", message = "{admin.catalog.code.pattern}")
    private String code;

    private boolean active = true;
}
