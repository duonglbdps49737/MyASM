package poly.asmjav203.entity;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "consultant_translations")
@Getter
@Setter
@NoArgsConstructor
public class ConsultantTranslationEntity implements LocalizedTranslation {
    @EmbeddedId
    @AttributeOverride(name = "parentId", column = @Column(name = "consultant_id"))
    private TranslationId id;

    @MapsId("parentId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "consultant_id", nullable = false)
    private ConsultantEntity consultant;

    @Column(name = "specialty", nullable = false, length = 150)
    private String specialty;

    @Column(name = "introduction", nullable = false, length = 2000)
    private String introduction;
}
