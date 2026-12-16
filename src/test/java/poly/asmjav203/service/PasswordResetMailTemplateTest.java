package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@SpringBootTest
@ActiveProfiles("test")
class PasswordResetMailTemplateTest {
    @Autowired
    private TemplateEngine templateEngine;

    @Test
    @DisplayName("TC-AUTH-033 — Mẫu email khôi phục mật khẩu chuẩn song ngữ Việt–Anh và chống chèn mã độc (XSS)")
    @Tag("smoke")
    void passwordResetMailTemplate_rendersVietnameseAndEnglishSafely() {
        String resetUrl = "http://localhost:8080/reset-password?token=abc123";

        Context viContext = new Context(Locale.forLanguageTag("vi"));
        viContext.setVariable("lang", "vi");
        viContext.setVariable("fullName", "Nguyễn <script>alert(1)</script>");
        viContext.setVariable("accountEmail", "student@example.test");
        viContext.setVariable("resetUrl", resetUrl);
        viContext.setVariable("ttlMinutes", 15);

        String viHtml = templateEngine.process("mail/password-reset", viContext);
        assertTrue(viHtml.contains("CareerPath"));
        assertTrue(viHtml.contains("Đặt lại mật khẩu"));
        assertTrue(viHtml.contains("15 phút"));
        assertTrue(viHtml.contains(resetUrl));
        assertTrue(viHtml.contains("&lt;script&gt;"));
        assertFalse(viHtml.contains("<script>alert(1)</script>"));
        assertFalse(viHtml.contains("??mail.reset."));

        Context enContext = new Context(Locale.forLanguageTag("en"));
        enContext.setVariable("lang", "en");
        enContext.setVariable("fullName", "Alex Tran");
        enContext.setVariable("accountEmail", "student@example.test");
        enContext.setVariable("resetUrl", resetUrl);
        enContext.setVariable("ttlMinutes", 15);

        String enHtml = templateEngine.process("mail/password-reset", enContext);
        assertTrue(enHtml.contains("Reset your password"));
        assertTrue(enHtml.contains("Hello Alex Tran,"));
        assertTrue(enHtml.contains("15 minutes"));
        assertTrue(enHtml.contains(resetUrl));
        assertFalse(enHtml.contains("??mail.reset."));
    }
}
