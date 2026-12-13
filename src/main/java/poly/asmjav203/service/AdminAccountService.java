package poly.asmjav203.service;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.support.Roles;
import poly.asmjav203.support.Texts;

@Service
public class AdminAccountService {
    public static final String ADMIN_ROLE = Roles.ADMIN;
    public static final String CONSULTANT_ROLE = Roles.CONSULTANT;

    private final AccountRepository accountRepository;
    private final RoleRepository roleRepository;
    private final NotificationService notificationService;

    public AdminAccountService(
            AccountRepository accountRepository,
            RoleRepository roleRepository,
            NotificationService notificationService) {
        this.accountRepository = accountRepository;
        this.roleRepository = roleRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<AccountRoleSummary> findAll(String keyword) {
        String lower = Texts.lower(keyword);
        String pattern = lower.isEmpty() ? null : Texts.containsPattern(lower);
        return accountRepository.searchWithRoles(pattern).stream()
                .map(AdminAccountService::toSummary)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> findAllRoleCodes() {
        return roleRepository.findAllByOrderByCodeAsc().stream()
                .map(RoleEntity::getCode)
                .toList();
    }

    @Transactional
    public RoleUpdateOutcome updateRoles(long accountId, Set<String> requestedRoleCodes, String currentAdminEmail) {
        Set<String> roles = normalizeRoleCodes(requestedRoleCodes);
        if (roles.isEmpty()) {
            return RoleUpdateOutcome.EMPTY_ROLES;
        }

        Map<String, RoleEntity> roleByCode = new LinkedHashMap<>();
        roleRepository.findAllByOrderByCodeAsc().forEach(role -> roleByCode.put(role.getCode(), role));
        if (!roleByCode.keySet().containsAll(roles)) {
            return RoleUpdateOutcome.INVALID_ROLES;
        }

        Optional<AccountEntity> accountOpt = accountRepository.findWithRolesById(accountId);
        if (accountOpt.isEmpty()) {
            return RoleUpdateOutcome.ACCOUNT_NOT_FOUND;
        }
        AccountEntity account = accountOpt.get();
        boolean removesAdmin = !roles.contains(ADMIN_ROLE);
        if (removesAdmin && account.getEmail().equalsIgnoreCase(Texts.trimToEmpty(currentAdminEmail))) {
            return RoleUpdateOutcome.CANNOT_REVOKE_OWN_ADMIN;
        }
        boolean currentlyAdmin = account.getRoles().stream()
                .anyMatch(role -> ADMIN_ROLE.equals(role.getCode()));
        if (removesAdmin && currentlyAdmin && accountRepository.countByRoleCode(ADMIN_ROLE) <= 1) {
            return RoleUpdateOutcome.CANNOT_REVOKE_LAST_ADMIN;
        }

        Set<RoleEntity> updatedRoles = roles.stream()
                .map(roleByCode::get)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        account.setRoles(updatedRoles);
        accountRepository.save(account);

        String rolesText = String.join(", ", roles);
        notificationService.notifyAccount(
                accountId,
                "ROLE_UPDATED",
                "Vai trò tài khoản của bạn đã được cập nhật: " + rolesText + ".",
                "Your account roles were updated: " + rolesText + ".",
                "/home/index");
        return RoleUpdateOutcome.UPDATED;
    }

    static AccountRoleSummary toSummary(AccountEntity account) {
        Set<String> roleCodes = account.getRoles().stream()
                .map(RoleEntity::getCode)
                .sorted()
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new AccountRoleSummary(
                account.getId(), account.getEmail(), account.getFullName(), account.getCreatedAt(), roleCodes);
    }

    private static Set<String> normalizeRoleCodes(Set<String> rawCodes) {
        Set<String> normalized = new TreeSet<>();
        if (rawCodes != null) {
            rawCodes.stream().map(Texts::upper).filter(code -> !code.isEmpty()).forEach(normalized::add);
        }
        return normalized;
    }

    public enum RoleUpdateOutcome {
        UPDATED,
        ACCOUNT_NOT_FOUND,
        EMPTY_ROLES,
        INVALID_ROLES,
        CANNOT_REVOKE_OWN_ADMIN,
        CANNOT_REVOKE_LAST_ADMIN
    }
}
