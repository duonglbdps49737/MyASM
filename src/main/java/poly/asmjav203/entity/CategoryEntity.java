package poly.asmjav203.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "consultation_categories")
@Getter
@Setter
@NoArgsConstructor
public class CategoryEntity extends CatalogItemEntity {
    @BatchSize(size = 50)
    @OneToMany(mappedBy = "category", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<CategoryTranslationEntity> translations = new ArrayList<>();

    @OneToMany(mappedBy = "category", fetch = FetchType.LAZY)
    private List<PackageEntity> packages = new ArrayList<>();

    public void upsertTranslation(String locale, String name, String description) {
        CategoryTranslationEntity translation = LocalizedTranslation.findExact(translations, locale)
                .orElseGet(() -> {
                    CategoryTranslationEntity created = new CategoryTranslationEntity();
                    created.setId(new TranslationId(getId(), locale));
                    created.setCategory(this);
                    translations.add(created);
                    return created;
                });
        translation.setName(name);
        translation.setDescription(description);
    }
}
