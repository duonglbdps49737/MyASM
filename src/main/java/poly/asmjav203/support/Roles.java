package poly.asmjav203.support;

/** Single source of truth for CareerPath role codes and Spring Security authorities. */
public final class Roles {
    public static final String STUDENT = "STUDENT";
    public static final String CONSULTANT = "CONSULTANT";
    public static final String ADMIN = "ADMIN";

    public static final String ROLE_PREFIX = "ROLE_";
    public static final String ROLE_STUDENT = ROLE_PREFIX + STUDENT;
    public static final String ROLE_CONSULTANT = ROLE_PREFIX + CONSULTANT;
    public static final String ROLE_ADMIN = ROLE_PREFIX + ADMIN;

    private Roles() {
    }

    public static String authorityOf(String roleCode) {
        return ROLE_PREFIX + roleCode;
    }
}
