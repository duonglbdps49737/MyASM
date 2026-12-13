package poly.asmjav203.service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.PermissionEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.support.Roles;
import poly.asmjav203.support.Texts;

@Service
public class AccountService implements UserDetailsService {
    static final String DEFAULT_ROLE = Roles.STUDENT;
    private static final int MAX_EMAIL_LENGTH = 254;
    private static final int BCRYPT_MAX_BYTES = 72;

    private final AccountRepository accountRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;

    @Autowired
    public AccountService(
            AccountRepository accountRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            NotificationService notificationService) {
        this.accountRepository = accountRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
    }

    AccountService(
            AccountRepository accountRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder) {
        this(accountRepository, roleRepository, passwordEncoder, null);
    }

    @Transactional
    public void register(String email, String fullName, String rawPassword) {
        String normalizedEmail = normalizeEmail(email);
        if (accountRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateKeyException("Email already exists: " + normalizedEmail);
        }
        RoleEntity studentRole = roleRepository.findByCode(DEFAULT_ROLE)
                .orElseThrow(() -> new IllegalStateException(
                        "The STUDENT role is missing; apply the CareerPath database migration."));

        AccountEntity account = new AccountEntity();
        account.setEmail(normalizedEmail);
        account.setFullName(Texts.trimToEmpty(fullName));
        account.setPasswordHash(passwordEncoder.encode(rawPassword));
        account.getRoles().add(studentRole);

        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateKeyException("Email already exists: " + normalizedEmail, exception);
        }
    }

    public static boolean passwordFitsBcrypt(String password) {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail.isEmpty() || normalizedEmail.length() > MAX_EMAIL_LENGTH) {
            throw new UsernameNotFoundException("Account not found");
        }
        AccountEntity account = accountRepository.findWithRolesAndPermissionsByEmail(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found"));

        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        for (RoleEntity role : account.getRoles()) {
            authorities.add(new SimpleGrantedAuthority(Roles.authorityOf(role.getCode())));
            for (PermissionEntity permission : role.getPermissions()) {
                authorities.add(new SimpleGrantedAuthority(permission.getCode()));
            }
        }
        if (authorities.isEmpty()) {
            throw new UsernameNotFoundException("Account has no assigned role");
        }
        return User.withUsername(normalizedEmail)
                .password(account.getPasswordHash())
                .authorities(authorities)
                .build();
    }

    @Transactional(readOnly = true)
    public Optional<AccountRoleSummary> findProfile(String email) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail.isEmpty()) {
            return Optional.empty();
        }
        return accountRepository.findWithRolesAndPermissionsByEmail(normalizedEmail)
                .map(AdminAccountService::toSummary);
    }

    @Transactional
    public boolean updateFullName(String email, String rawFullName) {
        String normalizedEmail = normalizeEmail(email);
        String trimmedName = Texts.trimToEmpty(rawFullName);
        if (normalizedEmail.isEmpty() || trimmedName.isEmpty()) {
            return false;
        }
        return accountRepository.findByEmail(normalizedEmail)
                .map(account -> {
                    account.setFullName(trimmedName);
                    accountRepository.save(account);
                    return true;
                })
                .orElse(false);
    }

    /**
     * Changes the signed-in account's password after verifying the current BCrypt hash.
     * Updating {@code password_hash} also invalidates any previously issued Remember-Me cookies.
     */
    @Transactional
    public PasswordChangeOutcome changePassword(
            String email, String currentRawPassword, String newRawPassword) {
        if (!passwordFitsBcrypt(newRawPassword) || newRawPassword == null || newRawPassword.isBlank()) {
            return PasswordChangeOutcome.PASSWORD_TOO_LONG;
        }
        Optional<AccountEntity> accountOpt = accountRepository.findByEmail(normalizeEmail(email));
        if (accountOpt.isEmpty()) {
            return PasswordChangeOutcome.ACCOUNT_NOT_FOUND;
        }
        AccountEntity account = accountOpt.get();
        if (currentRawPassword == null || !passwordEncoder.matches(currentRawPassword, account.getPasswordHash())) {
            return PasswordChangeOutcome.INVALID_CURRENT_PASSWORD;
        }
        if (passwordEncoder.matches(newRawPassword, account.getPasswordHash())) {
            return PasswordChangeOutcome.SAME_AS_CURRENT;
        }
        account.setPasswordHash(passwordEncoder.encode(newRawPassword));
        accountRepository.save(account);

        if (notificationService != null) {
            notificationService.notifyAccount(
                    account.getId(),
                    "PASSWORD_CHANGED",
                    "Mật khẩu tài khoản của bạn vừa được thay đổi thành công.",
                    "Your account password was successfully changed.",
                    "/account/profile");
        }
        return PasswordChangeOutcome.UPDATED;
    }

    static String normalizeEmail(String email) {
        return Texts.lower(email);
    }

    public enum PasswordChangeOutcome {
        UPDATED,
        ACCOUNT_NOT_FOUND,
        INVALID_CURRENT_PASSWORD,
        SAME_AS_CURRENT,
        PASSWORD_TOO_LONG
    }
}
