package poly.asmjav203.model;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.Getter;

@Getter
public class AccountRoleSummary {
    private final Long id;
    private final String email;
    private final String fullName;
    private final LocalDateTime createdAt;
    private final Set<String> roles;

    public AccountRoleSummary(
            Long id,
            String email,
            String fullName,
            LocalDateTime createdAt,
            Set<String> roles) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.createdAt = createdAt;
        this.roles = roles == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(roles));
    }

    public boolean hasRole(String roleCode) {
        return roleCode != null && roles.contains(roleCode);
    }
}
