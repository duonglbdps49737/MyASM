package poly.asmjav203.support;

import java.util.Locale;

/** Null-safe string normalization shared by services and repositories. */
public final class Texts {
    private Texts() {
    }

    /** Trims the value; {@code null} becomes an empty string. */
    public static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    /** Trims the value; {@code null} or blank becomes {@code null}. */
    public static String trimToNull(String value) {
        String trimmed = trimToEmpty(value);
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Trims and lower-cases using {@link Locale#ROOT}; {@code null} becomes an empty string. */
    public static String lower(String value) {
        return trimToEmpty(value).toLowerCase(Locale.ROOT);
    }

    /** Trims and upper-cases using {@link Locale#ROOT}; {@code null} becomes an empty string. */
    public static String upper(String value) {
        return trimToEmpty(value).toUpperCase(Locale.ROOT);
    }

    /** Case-insensitive "contains" where {@code lowerTerm} is already lower-cased. */
    public static boolean containsIgnoreCase(String value, String lowerTerm) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowerTerm);
    }

    /** Cuts the trimmed value to {@code maxLength}; {@code null} becomes an empty string. */
    public static String truncate(String value, int maxLength) {
        String trimmed = trimToEmpty(value);
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    /** Escapes {@code \ % _} for a JPQL/SQL {@code LIKE ... ESCAPE '\'} pattern and wraps it in {@code %}. */
    public static String containsPattern(String lowerTerm) {
        return "%" + lowerTerm.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
