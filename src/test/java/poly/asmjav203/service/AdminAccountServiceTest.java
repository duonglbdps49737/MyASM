package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.service.AdminAccountService.RoleUpdateOutcome;

class AdminAccountServiceTest {
    private AccountRepository accountRepository;
    private RoleRepository roleRepository;
    private NotificationService notificationService;
    private AdminAccountService adminAccountService;
    private RoleEntity adminRole;
    private RoleEntity studentRole;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        roleRepository = mock(RoleRepository.class);
        notificationService = mock(NotificationService.class);
        adminAccountService = new AdminAccountService(accountRepository, roleRepository, notificationService);

        adminRole = new RoleEntity();
        adminRole.setId(1);
        adminRole.setCode("ADMIN");
        studentRole = new RoleEntity();
        studentRole.setId(2);
        studentRole.setCode("STUDENT");
    }

    @Test
    @DisplayName("TC-ADM-016 — Chuẩn hóa từ khóa tìm kiếm tài khoản về chữ thường không phân biệt hoa/thường")
    @Tag("smoke")
    void findAll_normalizesKeywordAndDelegates() {
        AccountEntity account = new AccountEntity();
        account.setId(1L);
        account.setEmail("admin@example.test");
        account.setFullName("Admin");
        account.setCreatedAt(LocalDateTime.of(2026, 12, 11, 8, 0));
        account.getRoles().add(studentRole);
        account.getRoles().add(adminRole);
        when(accountRepository.searchWithRoles("%admin%")).thenReturn(List.of(account));

        List<AccountRoleSummary> accounts = adminAccountService.findAll("  ADMIN  ");

        assertEquals(1, accounts.size());
        assertEquals(Set.of("STUDENT", "ADMIN"), accounts.get(0).getRoles());
    }

    @Test
    @DisplayName("TC-ADM-019 — Không cho phép gỡ sạch toàn bộ vai trò của một tài khoản")
    @Tag("regression")
    void updateRoles_emptyRoles_returnsEmptyRoles() {
        RoleUpdateOutcome outcome = adminAccountService.updateRoles(2L, Set.of(), "admin@example.test");

        assertEquals(RoleUpdateOutcome.EMPTY_ROLES, outcome);
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-ADM-020 — Chặn Quản trị viên tự gỡ quyền Quản trị của chính mình")
    @Tag("smoke")
    void updateRoles_selfDemotion_returnsCannotRevokeOwnAdmin() {
        stubAvailableRoles();
        AccountEntity admin = account(1L, "admin@example.test", adminRole);
        when(accountRepository.findWithRolesById(1L)).thenReturn(Optional.of(admin));

        RoleUpdateOutcome outcome = adminAccountService.updateRoles(1L, Set.of("STUDENT"), "ADMIN@Example.Test");

        assertEquals(RoleUpdateOutcome.CANNOT_REVOKE_OWN_ADMIN, outcome);
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-ADM-020 — Chặn gỡ quyền của Quản trị viên cuối cùng còn lại trên hệ thống")
    @Tag("regression")
    void updateRoles_lastAdmin_returnsCannotRevokeLastAdmin() {
        stubAvailableRoles();
        AccountEntity lastAdmin = account(2L, "other-admin@example.test", adminRole);
        when(accountRepository.findWithRolesById(2L)).thenReturn(Optional.of(lastAdmin));
        when(accountRepository.countByRoleCode("ADMIN")).thenReturn(1L);

        RoleUpdateOutcome outcome = adminAccountService.updateRoles(2L, Set.of("STUDENT"), "super@example.test");

        assertEquals(RoleUpdateOutcome.CANNOT_REVOKE_LAST_ADMIN, outcome);
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-ADM-018 — Cập nhật vai trò tài khoản thành công và gửi thông báo tới người dùng")
    @Tag("smoke")
    void updateRoles_validUpdate_replacesAccountRolesAndNotifies() {
        stubAvailableRoles();
        AccountEntity student = account(3L, "student@example.test", studentRole);
        when(accountRepository.findWithRolesById(3L)).thenReturn(Optional.of(student));

        RoleUpdateOutcome outcome = adminAccountService.updateRoles(
                3L, Set.of("student", "ADMIN"), "admin@example.test");

        assertEquals(RoleUpdateOutcome.UPDATED, outcome);
        assertEquals(Set.of(adminRole, studentRole), student.getRoles());
        verify(accountRepository).save(student);
        verify(notificationService).notifyAccount(
                eq(3L), eq("ROLE_UPDATED"), contains("ADMIN, STUDENT"), contains("ADMIN, STUDENT"), eq("/home/index"));
    }

    private void stubAvailableRoles() {
        when(roleRepository.findAllByOrderByCodeAsc()).thenReturn(List.of(adminRole, studentRole));
    }

    private static AccountEntity account(Long id, String email, RoleEntity... roles) {
        AccountEntity entity = new AccountEntity();
        entity.setId(id);
        entity.setEmail(email);
        for (RoleEntity role : roles) {
            entity.getRoles().add(role);
        }
        return entity;
    }
}
