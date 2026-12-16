package poly.asmjav203.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;

class LogInterceptorTest {
    private final LogInterceptor interceptor = new LogInterceptor();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("TC-DATA-005 — Ghi nhật ký truy cập an toàn cho cả khách chưa đăng nhập lẫn người dùng bị chặn quyền")
    @Tag("smoke")
    void afterCompletion_handlesAnonymousAndAuthenticatedRequests() {
        MockHttpServletRequest guestRequest = new MockHttpServletRequest("GET", "/home/index");
        MockHttpServletResponse okResponse = new MockHttpServletResponse();
        okResponse.setStatus(200);
        assertDoesNotThrow(() -> interceptor.afterCompletion(guestRequest, okResponse, new Object(), null));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "student@example.test",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        MockHttpServletRequest adminRequest = new MockHttpServletRequest("GET", "/admin/bookings");
        MockHttpServletResponse forbiddenResponse = new MockHttpServletResponse();
        forbiddenResponse.setStatus(403);
        assertDoesNotThrow(() -> interceptor.afterCompletion(adminRequest, forbiddenResponse, new Object(), null));
    }
}
