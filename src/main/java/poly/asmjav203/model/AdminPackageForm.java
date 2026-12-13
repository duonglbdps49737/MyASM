package poly.asmjav203.model;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminPackageForm extends AdminCatalogForm {
    @NotNull(message = "{admin.catalog.package.category.required}")
    @Positive(message = "{admin.catalog.package.category.required}")
    private Integer categoryId;

    @NotNull(message = "{admin.catalog.package.consultant.required}")
    @Positive(message = "{admin.catalog.package.consultant.required}")
    private Integer consultantId;

    @NotNull(message = "{admin.catalog.package.price.required}")
    @DecimalMin(value = "0.00", message = "{admin.catalog.package.price.min}")
    private BigDecimal price;

    @NotNull(message = "{admin.catalog.package.duration.required}")
    @Min(value = 1, message = "{admin.catalog.package.duration.min}")
    @Max(value = 480, message = "{admin.catalog.package.duration.max}")
    private Integer durationMinutes;

    @NotBlank(message = "{admin.catalog.package.image.required}")
    @Size(max = 500, message = "{admin.catalog.package.image.max}")
    @Pattern(regexp = "^/images/(?!.*\\.\\.)[A-Za-z0-9._/-]+$", message = "{admin.catalog.package.image.pattern}")
    private String imageUrl = "/images/career.svg";

    private boolean featured;

    @NotBlank(message = "{admin.catalog.nameVi.required}")
    @Size(max = 200, message = "{admin.catalog.name.max}")
    private String nameVi;

    @NotBlank(message = "{admin.catalog.descriptionVi.required}")
    @Size(max = 2000, message = "{admin.catalog.description.max2000}")
    private String descriptionVi;

    @NotBlank(message = "{admin.catalog.nameEn.required}")
    @Size(max = 200, message = "{admin.catalog.name.max}")
    private String nameEn;

    @NotBlank(message = "{admin.catalog.descriptionEn.required}")
    @Size(max = 2000, message = "{admin.catalog.description.max2000}")
    private String descriptionEn;

    private String categoryName;
    private String consultantName;
}
