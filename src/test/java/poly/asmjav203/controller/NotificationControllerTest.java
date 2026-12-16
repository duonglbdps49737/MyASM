package poly.asmjav203.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.service.NotificationService;

@WebMvcTest(NotificationController.class)
@Import(SecurityConfig.class)
class NotificationControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationService notificationService;

    @Test
    @DisplayName("TC-NOTIF-001 — Khách chưa đăng nhập đánh dấu đã đọc thông báo bị chuyển về Đăng nhập")
    @Tag("smoke")
    void markAllRead_anonymous_redirectsToLogin() throws Exception {
        mockMvc.perform(post("/notifications/read-all").with(csrf()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("TC-NOTIF-001 — Chặn đánh dấu đã đọc thông báo khi thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void markAllRead_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/notifications/read-all").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-NOTIF-003 — Đánh dấu tất cả thông báo đã đọc và quay về đúng trang đang xem")
    @Tag("smoke")
    void markAllRead_student_redirectsToSafeReturnUrl() throws Exception {
        mockMvc.perform(post("/notifications/read-all")
                        .param("returnUrl", "/consultation/list?page=1")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/consultation/list?page=1"));

        verify(notificationService).markAllRead("student@example.test");
    }

    @Test
    @DisplayName("TC-NOTIF-002 — Bấm vào một thông báo sẽ đánh dấu đã đọc và mở đúng trang đích")
    @Tag("smoke")
    void markReadAndOpen_admin_redirectsToTargetUrl() throws Exception {
        when(notificationService.markReadAndGetTargetUrl(12L, "admin@example.test"))
                .thenReturn(Optional.of("/admin/bookings/5"));

        mockMvc.perform(post("/notifications/12/read")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/bookings/5"));
    }

    @Test
    @DisplayName("TC-NOTIF-004 — Chặn chuyển hướng sang trang web lạ độc hại (Open Redirect) qua tham số quay về")
    @Tag("regression")
    void markAllRead_externalReturnUrl_sanitizesToHome() throws Exception {
        mockMvc.perform(post("/notifications/read-all")
                        .param("returnUrl", "https://evil.example/phish")
                        .with(csrf())
                        .with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/home/index"));
    }
}
