package poly.asmjav203.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Reusable composite key {@code (parentId, locale)} for all {@code *_translations} tables. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class TranslationId implements Serializable {
    private Integer parentId;

    @Column(name = "locale", nullable = false, length = 10)
    private String locale;
}
