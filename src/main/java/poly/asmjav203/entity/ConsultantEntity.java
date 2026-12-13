package poly.asmjav203.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

@Entity
@Table(name = "consultants")
@Getter
@Setter
@NoArgsConstructor
public class ConsultantEntity extends AuditedCatalogItemEntity {
    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", unique = true)
    private AccountEntity account;

    @BatchSize(size = 50)
    @OneToMany(mappedBy = "consultant", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<ConsultantTranslationEntity> translations = new ArrayList<>();

    public void upsertTranslation(String locale, String specialty, String introduction) {
        ConsultantTranslationEntity translation = LocalizedTranslation.findExact(translations, locale)
                .orElseGet(() -> {
                    ConsultantTranslationEntity created = new ConsultantTranslationEntity();
                    created.setId(new TranslationId(getId(), locale));
                    created.setConsultant(this);
                    translations.add(created);
                    return created;
                });
        translation.setSpecialty(specialty);
        translation.setIntroduction(introduction);
    }
}
