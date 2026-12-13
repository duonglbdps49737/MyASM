package poly.asmjav203.entity;

import java.util.Collection;
import java.util.Optional;
import poly.asmjav203.support.Languages;

/** Common contract and lookup helper for entities in {@code *_translations} tables. */
public interface LocalizedTranslation {
    TranslationId getId();

    default String locale() {
        return getId() == null ? null : getId().getLocale();
    }

    /** Finds the exact locale translation (no fallback). */
    static <T extends LocalizedTranslation> Optional<T> findExact(Collection<T> translations, String locale) {
        if (translations == null) {
            return Optional.empty();
        }
        String target = Languages.of(locale);
        return translations.stream()
                .filter(t -> target.equalsIgnoreCase(t.locale()))
                .findFirst();
    }

    /** Finds the translation for {@code locale}, falling back to Vietnamese ({@code "vi"}). */
    static <T extends LocalizedTranslation> Optional<T> findWithFallback(Collection<T> translations, String locale) {
        Optional<T> exact = findExact(translations, locale);
        if (exact.isPresent()) {
            return exact;
        }
        return Languages.VI.equals(Languages.of(locale))
                ? Optional.empty()
                : findExact(translations, Languages.VI);
    }
}
