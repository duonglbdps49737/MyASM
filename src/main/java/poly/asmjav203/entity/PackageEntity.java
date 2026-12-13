package poly.asmjav203.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "consultation_packages")
@Getter
@Setter
@NoArgsConstructor
public class PackageEntity extends AuditedCatalogItemEntity {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private CategoryEntity category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consultant_id", nullable = false)
    private ConsultantEntity consultant;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    @Column(name = "image_url", nullable = false, length = 500)
    private String imageUrl;

    @Column(name = "is_featured", nullable = false)
    private boolean featured;

    @BatchSize(size = 50)
    @OneToMany(mappedBy = "consultationPackage", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<PackageTranslationEntity> translations = new ArrayList<>();

    public boolean isBookable() {
        return isActive()
                && category != null && category.isActive()
                && consultant != null && consultant.isActive();
    }

    public void upsertTranslation(String locale, String name, String description) {
        PackageTranslationEntity translation = LocalizedTranslation.findExact(translations, locale)
                .orElseGet(() -> {
                    PackageTranslationEntity created = new PackageTranslationEntity();
                    created.setId(new TranslationId(getId(), locale));
                    created.setConsultationPackage(this);
                    translations.add(created);
                    return created;
                });
        translation.setName(name);
        translation.setDescription(description);
    }
}
