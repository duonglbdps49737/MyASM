package poly.asmjav203.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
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
import java.util.Optional;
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
import poly.asmjav203.service.AccountService;
import poly.asmjav203.service.AccountService.PasswordChangeOutcome;

@WebMvcTest(AccountProfileController.class)
@Import(SecurityConfig.class)
class AccountProfileControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @Test
    @DisplayName("TC-AUTH-034 — Khách chưa đăng nhập không thể mở trang Hồ sơ cá nhân hoặc Đổi mật khẩu")
    @Tag("smoke")
    void anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/account/profile"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/account/change-password"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("TC-AUTH-035 — Người dùng đăng nhập xem và cập nhật họ tên trên trang Hồ sơ cá nhân")
    @Tag("smoke")
    void profile_viewAndUpdate_succeeds() throws Exception {
        AccountRoleSummary summary = new AccountRoleSummary(
                5L, "student@example.test", "Nguyễn Văn A", LocalDateTime.of(2026, 12, 1, 9, 0), Set.of("STUDENT"));
        when(accountService.findProfile("student@example.test")).thenReturn(Optional.of(summary));
        when(accountService.updateFullName("student@example.test", "Nguyễn Văn B")).thenReturn(true);

        mockMvc.perform(get("/account/profile").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("account/profile"))
                .andExpect(model().attribute("accountProfile", summary));

        mockMvc.perform(post("/account/profile")
                        .param("fullName", "Nguyễn Văn B")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/account/profile"))
                .andExpect(flash().attribute("profileUpdated", true));
    }

    @Test
    @DisplayName("TC-AUTH-036 — Chặn cập nhật hồ sơ khi bỏ trống họ tên hoặc thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void profile_missingCsrfAndBlankName_rejected() throws Exception {
        mockMvc.perform(post("/account/profile")
                        .param("fullName", "Nguyễn Văn B")
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());

        AccountRoleSummary summary = new AccountRoleSummary(
                5L, "student@example.test", "Nguyễn Văn A", LocalDateTime.now(), Set.of("STUDENT"));
        when(accountService.findProfile("student@example.test")).thenReturn(Optional.of(summary));

        mockMvc.perform(post("/account/profile")
                        .param("fullName", "   ")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("account/profile"))
                .andExpect(model().attributeHasFieldErrors("profileForm", "fullName"));

        verify(accountService, never()).updateFullName(anyString(), anyString());
    }

    @Test
    @DisplayName("TC-AUTH-037 — Đổi mật khẩu thành công sau khi xác minh mật khẩu hiện tại")
    @Tag("smoke")
    void changePassword_valid_redirectsWithFlash() throws Exception {
        when(accountService.changePassword("cv@example.test", "OldPass123!", "NewPass456!"))
                .thenReturn(PasswordChangeOutcome.UPDATED);

        mockMvc.perform(post("/account/change-password")
                        .param("currentPassword", "OldPass123!")
                        .param("password", "NewPass456!")
                        .param("confirmPassword", "NewPass456!")
                        .with(csrf())
                        .with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/account/change-password"))
                .andExpect(flash().attribute("passwordChanged", true));
    }

    @Test
    @DisplayName("TC-AUTH-038 — Từ chối đổi mật khẩu khi sai mật khẩu cũ, đặt trùng cũ hoặc xác nhận lệch")
    @Tag("regression")
    void changePassword_invalidCases_returnsFormWithFieldErrors() throws Exception {
        when(accountService.changePassword("student@example.test", "WrongPass!", "NewPass456!"))
                .thenReturn(PasswordChangeOutcome.INVALID_CURRENT_PASSWORD);
        when(accountService.changePassword("student@example.test", "OldPass123!", "OldPass123!"))
                .thenReturn(PasswordChangeOutcome.SAME_AS_CURRENT);

        mockMvc.perform(post("/account/change-password")
                        .param("currentPassword", "WrongPass!")
                        .param("password", "NewPass456!")
                        .param("confirmPassword", "NewPass456!")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("account/change-password"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "currentPassword"));

        mockMvc.perform(post("/account/change-password")
                        .param("currentPassword", "OldPass123!")
                        .param("password", "OldPass123!")
                        .param("confirmPassword", "OldPass123!")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("account/change-password"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "password"));

        mockMvc.perform(post("/account/change-password")
                        .param("currentPassword", "OldPass123!")
                        .param("password", "NewPass456!")
                        .param("confirmPassword", "Different999!")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isOk())
                .andExpect(view().name("account/change-password"))
                .andExpect(model().attributeHasFieldErrors("changePasswordForm", "confirmPassword"));
    }
}
