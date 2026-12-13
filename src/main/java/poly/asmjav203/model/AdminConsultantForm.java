package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminConsultantForm extends AdminCatalogForm {
    @NotBlank(message = "{admin.catalog.consultant.fullName.required}")
    @Size(max = 100, message = "{admin.catalog.consultant.fullName.max}")
    private String fullName;

    @NotBlank(message = "{admin.catalog.consultant.specialtyVi.required}")
    @Size(max = 150, message = "{admin.catalog.consultant.specialty.max}")
    private String specialtyVi;

    @NotBlank(message = "{admin.catalog.consultant.introductionVi.required}")
    @Size(max = 2000, message = "{admin.catalog.description.max2000}")
    private String introductionVi;

    @NotBlank(message = "{admin.catalog.consultant.specialtyEn.required}")
    @Size(max = 150, message = "{admin.catalog.consultant.specialty.max}")
    private String specialtyEn;

    @NotBlank(message = "{admin.catalog.consultant.introductionEn.required}")
    @Size(max = 2000, message = "{admin.catalog.description.max2000}")
    private String introductionEn;

    private Long accountId;
    private String accountEmail;
    private String accountFullName;
}
