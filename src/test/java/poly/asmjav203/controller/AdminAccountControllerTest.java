package poly.asmjav203.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.service.AdminAccountService;
import poly.asmjav203.service.AdminAccountService.RoleUpdateOutcome;

@WebMvcTest(AdminAccountController.class)
@Import(SecurityConfig.class)
class AdminAccountControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminAccountService adminAccountService;

    @Test
    @DisplayName("TC-ADM-016 — Chặn Sinh viên truy cập trang Quản lý tài khoản (lỗi 403)")
    @Tag("smoke")
    void list_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/accounts").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-016 — Quản trị viên xem và tìm kiếm danh sách tài khoản hệ thống")
    @Tag("smoke")
    void list_adminRole_rendersAccounts() throws Exception {
        when(adminAccountService.findAll("sv"))
                .thenReturn(List.of(new AccountRoleSummary(
                        2L, "sv@example.test", "Sinh viên", LocalDateTime.of(2026, 12, 11, 9, 0), Set.of("STUDENT"))));
        when(adminAccountService.findAllRoleCodes()).thenReturn(List.of("ADMIN", "STUDENT"));

        mockMvc.perform(get("/admin/accounts").param("keyword", "sv").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/accounts/list"))
                .andExpect(model().attributeExists("accounts", "availableRoles", "keyword"));

        verify(adminAccountService).findAll("sv");
    }

    @Test
    @DisplayName("TC-ADM-017 — Chặn thay đổi phân quyền tài khoản khi thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void updateRoles_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/admin/accounts/2/roles")
                        .param("roles", "STUDENT", "ADMIN")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-018 — Quản trị viên cập nhật vai trò tài khoản thành công và thông báo người dùng")
    @Tag("smoke")
    void updateRoles_valid_redirectsWithSuccessFlash() throws Exception {
        when(adminAccountService.updateRoles(2L, Set.of("STUDENT", "ADMIN"), "admin@example.test"))
                .thenReturn(RoleUpdateOutcome.UPDATED);

        mockMvc.perform(post("/admin/accounts/2/roles")
                        .param("roles", "STUDENT", "ADMIN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/accounts"))
                .andExpect(flash().attribute("accountRoleUpdated", true));
    }

    @Test
    @DisplayName("TC-ADM-020 — Chặn Quản trị viên tự gỡ quyền Quản trị của chính mình")
    @Tag("regression")
    void updateRoles_selfDemotion_redirectsWithErrorFlash() throws Exception {
        when(adminAccountService.updateRoles(1L, Set.of("STUDENT"), "admin@example.test"))
                .thenReturn(RoleUpdateOutcome.CANNOT_REVOKE_OWN_ADMIN);

        mockMvc.perform(post("/admin/accounts/1/roles")
                        .param("roles", "STUDENT")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/accounts"))
                .andExpect(flash().attribute("accountRoleErrorKey", "admin.accounts.error.selfDemotion"));
    }
}
