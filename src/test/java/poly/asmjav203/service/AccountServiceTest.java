package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.PermissionEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.service.AccountService.PasswordChangeOutcome;

class AccountServiceTest {
    private static final String RAW_PASSWORD = "QaPass123!";

    private AccountRepository accountRepository;
    private RoleRepository roleRepository;
    private PasswordEncoder passwordEncoder;
    private NotificationService notificationService;
    private AccountService accountService;
    private RoleEntity studentRole;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        roleRepository = mock(RoleRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        notificationService = mock(NotificationService.class);
        accountService = new AccountService(accountRepository, roleRepository, passwordEncoder, notificationService);

        studentRole = new RoleEntity();
        studentRole.setId(2);
        studentRole.setCode("STUDENT");
        when(roleRepository.findByCode("STUDENT")).thenReturn(Optional.of(studentRole));
        when(accountRepository.saveAndFlush(any(AccountEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Nested
    @DisplayName("Dữ liệu tài khoản được chuẩn hóa trước khi lưu")
    class RegistrationStorageTests {

        @Test
        @DisplayName("TC-AUTH-018 — Tự động chuyển email về chữ thường trước khi lưu")
        @Tag("regression")
        void register_mixedCaseEmail_sendsLowercaseEmailToRepository() {
            when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn("encoded-password");

            accountService.register("QA.Student@Example.Test", "QA Student", RAW_PASSWORD);

            AccountEntity saved = capturedSavedAccount();
            assertEquals("qa.student@example.test", saved.getEmail());
            assertTrue(saved.getRoles().contains(studentRole));
        }

        @Test
        @DisplayName("TC-AUTH-019 — Tự động cắt bỏ khoảng trắng thừa ở hai đầu họ tên khi đăng ký")
        @Tag("regression")
        void register_nameHasOuterSpaces_sendsTrimmedNameToRepository() {
            when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn("encoded-password");

            accountService.register("new.student@example.test", "  QA Student  ", RAW_PASSWORD);

            assertEquals("QA Student", capturedSavedAccount().getFullName());
        }

        @Test
        @DisplayName("TC-AUTH-020 — Mã hóa mật khẩu an toàn bằng BCrypt thay vì lưu chữ rõ")
        @Tag("regression")
        void register_validPassword_sendsMatchingBcryptHashToRepository() {
            PasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
            AccountService serviceWithBcrypt = new AccountService(accountRepository, roleRepository, bcrypt);

            serviceWithBcrypt.register("qa.student@example.test", "QA Student", RAW_PASSWORD);

            String storedPassword = capturedSavedAccount().getPasswordHash();
            assertNotEquals(RAW_PASSWORD, storedPassword);
            assertTrue(bcrypt.matches(RAW_PASSWORD, storedPassword));
        }

        @Test
        @DisplayName("TC-AUTH-021 — Chặn đăng ký trùng địa chỉ email đã tồn tại ở tầng nghiệp vụ")
        @Tag("regression")
        void register_duplicateEmail_throwsDuplicateKeyException() {
            when(accountRepository.existsByEmail("taken@example.test")).thenReturn(true);

            assertThrows(
                    DuplicateKeyException.class,
                    () -> accountService.register("TAKEN@example.test", "QA Student", RAW_PASSWORD));
        }

        @Test
        @DisplayName("TC-AUTH-016 — Báo lỗi an toàn nếu cơ sở dữ liệu chưa có vai trò Sinh viên mặc định")
        @Tag("regression")
        void register_missingStudentRole_throwsIllegalStateException() {
            when(roleRepository.findByCode("STUDENT")).thenReturn(Optional.empty());

            assertThrows(
                    IllegalStateException.class,
                    () -> accountService.register("qa.student@example.test", "QA Student", RAW_PASSWORD));
        }

        @Test
        @DisplayName("TC-AUTH-022 — Nạp đầy đủ vai trò và quyền hạn của tài khoản khi đăng nhập")
        @Tag("smoke")
        void loadUserByUsername_readsRolesAndPermissions() {
            PermissionEntity p1 = new PermissionEntity();
            p1.setCode("booking.read.all");
            PermissionEntity p2 = new PermissionEntity();
            p2.setCode("account.manage");
            RoleEntity adminRole = new RoleEntity();
            adminRole.setCode("ADMIN");
            adminRole.getPermissions().add(p1);
            adminRole.getPermissions().add(p2);

            AccountEntity account = new AccountEntity();
            account.setEmail("admin@example.test");
            account.setPasswordHash("$2a$12$hash");
            account.getRoles().add(adminRole);

            when(accountRepository.findWithRolesAndPermissionsByEmail("admin@example.test"))
                    .thenReturn(Optional.of(account));

            UserDetails userDetails = accountService.loadUserByUsername("  ADMIN@Example.Test ");
            Set<String> authorities = userDetails.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toSet());

            assertEquals("admin@example.test", userDetails.getUsername());
            assertTrue(authorities.contains("ROLE_ADMIN"));
            assertTrue(authorities.contains("booking.read.all"));
            assertTrue(authorities.contains("account.manage"));
        }

        @Test
        @DisplayName("TC-AUTH-022 — Từ chối đăng nhập khi không tìm thấy tài khoản hoặc tài khoản chưa có vai trò")
        @Tag("regression")
        void loadUserByUsername_missingAccountOrRoles_throwsNotFound() {
            when(accountRepository.findWithRolesAndPermissionsByEmail("missing@example.test"))
                    .thenReturn(Optional.empty());
            assertThrows(UsernameNotFoundException.class, () -> accountService.loadUserByUsername("missing@example.test"));

            AccountEntity noRole = new AccountEntity();
            noRole.setEmail("norole@example.test");
            noRole.setPasswordHash("$2a$12$hash");
            when(accountRepository.findWithRolesAndPermissionsByEmail("norole@example.test"))
                    .thenReturn(Optional.of(noRole));
            assertThrows(UsernameNotFoundException.class, () -> accountService.loadUserByUsername("norole@example.test"));
        }

        @Test
        @DisplayName("TC-AUTH-035 — Xem hồ sơ và lưu họ tên đã cắt khoảng trắng cho đúng tài khoản đang đăng nhập")
        @Tag("smoke")
        void profile_findAndUpdateFullName_succeeds() {
            AccountEntity account = new AccountEntity();
            account.setId(5L);
            account.setEmail("student@example.test");
            account.setFullName("Tên cũ");
            account.getRoles().add(studentRole);

            when(accountRepository.findWithRolesAndPermissionsByEmail("student@example.test"))
                    .thenReturn(Optional.of(account));
            when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(account));

            Optional<AccountRoleSummary> profile = accountService.findProfile("STUDENT@Example.Test");
            assertTrue(profile.isPresent());
            assertEquals("Tên cũ", profile.get().getFullName());
            assertTrue(profile.get().hasRole("STUDENT"));

            assertTrue(accountService.updateFullName("student@example.test", "  Nguyễn Văn Mới  "));
            assertEquals("Nguyễn Văn Mới", account.getFullName());
            verify(accountRepository).save(account);
            assertFalse(accountService.updateFullName("student@example.test", "   "));
        }

        @Test
        @DisplayName("TC-AUTH-037, TC-AUTH-038 — Xác minh mật khẩu cũ, chặn đặt trùng cũ, mã hóa mật khẩu mới và gửi thông báo")
        @Tag("smoke")
        void changePassword_validatesCurrentAndUpdatesBcryptAndNotifies() {
            PasswordEncoder bcrypt = new BCryptPasswordEncoder(4);
            AccountService serviceWithBcrypt =
                    new AccountService(accountRepository, roleRepository, bcrypt, notificationService);

            AccountEntity account = new AccountEntity();
            account.setId(5L);
            account.setEmail("student@example.test");
            account.setPasswordHash(bcrypt.encode("OldPass123!"));
            when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(account));

            assertEquals(
                    PasswordChangeOutcome.INVALID_CURRENT_PASSWORD,
                    serviceWithBcrypt.changePassword("student@example.test", "WrongPass!", "NewPass123!"));
            assertEquals(
                    PasswordChangeOutcome.SAME_AS_CURRENT,
                    serviceWithBcrypt.changePassword("student@example.test", "OldPass123!", "OldPass123!"));
            verify(accountRepository, never()).save(any());

            assertEquals(
                    PasswordChangeOutcome.UPDATED,
                    serviceWithBcrypt.changePassword("student@example.test", "OldPass123!", "NewPass456!"));
            assertTrue(bcrypt.matches("NewPass456!", account.getPasswordHash()));
            verify(accountRepository).save(account);
            verify(notificationService).notifyAccount(
                    eq(5L), eq("PASSWORD_CHANGED"), contains("thay đổi"), contains("changed"), eq("/account/profile"));
        }
    }

    private AccountEntity capturedSavedAccount() {
        ArgumentCaptor<AccountEntity> captor = ArgumentCaptor.forClass(AccountEntity.class);
        verify(accountRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
