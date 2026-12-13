package poly.asmjav203.support;

import java.util.Locale;
import org.springframework.context.i18n.LocaleContextHolder;

/**
 * The application stores content in two languages. Every lookup is normalized to one of the
 * supported codes so it can be passed safely to SQL as the translation locale.
 */
public final class Languages {
    public static final String VI = "vi";
    public static final String EN = "en";

    private Languages() {
    }

    /** Language of the current request: {@code "en"} or {@code "vi"} (default). */
    public static String current() {
        return of(LocaleContextHolder.getLocale());
    }

    public static String of(Locale locale) {
        return locale == null ? VI : of(locale.getLanguage());
    }

    public static String of(String language) {
        return EN.equalsIgnoreCase(language) ? EN : VI;
    }

    public static boolean isEnglish(String language) {
        return EN.equals(of(language));
    }
}
