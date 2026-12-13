package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCategoryForm extends AdminCatalogForm {
    @NotBlank(message = "{admin.catalog.nameVi.required}")
    @Size(max = 150, message = "{admin.catalog.name.max}")
    private String nameVi;

    @Size(max = 1000, message = "{admin.catalog.description.max}")
    private String descriptionVi;

    @NotBlank(message = "{admin.catalog.nameEn.required}")
    @Size(max = 150, message = "{admin.catalog.name.max}")
    private String nameEn;

    @Size(max = 1000, message = "{admin.catalog.description.max}")
    private String descriptionEn;
}
