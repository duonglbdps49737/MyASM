package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

class MailServiceTest {

    @Test
    @DisplayName("TC-AUTH-032 — Chế độ thử nghiệm chưa cấu hình SMTP vẫn ghi nhật ký an toàn và không treo hàng đợi")
    @Tag("smoke")
    @SuppressWarnings("unchecked")
    void processQueue_withoutSmtp_drainsQueueSafely() {
        ObjectProvider<JavaMailSender> emptyProvider = mock(ObjectProvider.class);
        MailService service = new MailService(emptyProvider, "", "");

        service.push("student@example.test", "Reset", "<p>Hi</p>", "resetUrl=http://localhost:8080/reset-password?token=abc");
        assertEquals(1, service.queuedCount());

        service.processQueue();

        assertEquals(0, service.queuedCount());
    }

    @Test
    @DisplayName("TC-AUTH-032 — Gửi email thật qua máy chủ SMTP khi đã cấu hình đầy đủ")
    @Tag("smoke")
    @SuppressWarnings("unchecked")
    void processQueue_withSmtp_sendsMimeMessage() {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage mimeMessage = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(mimeMessage);

        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);

        MailService service = new MailService(provider, "smtp.gmail.com", "noreply@careerpath.test");
        service.push("student@example.test", "Reset password", "<p>Link</p>", "resetUrl=...");
        service.processQueue();

        verify(sender).send(mimeMessage);
        assertEquals(0, service.queuedCount());
    }

    @Test
    @DisplayName("TC-AUTH-032 — Tự động chuyển sang ghi log an toàn khi bật SMTP nhưng để trống mật khẩu")
    @Tag("regression")
    @SuppressWarnings("unchecked")
    void processQueue_smtpAuthMissingPassword_fallsBackToDevLog() {
        JavaMailSender sender = mock(JavaMailSender.class);
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(sender);

        MailService service = new MailService(provider, "smtp.gmail.com", "user@gmail.com", "", true);
        service.push("student@example.test", "Reset password", "<p>Link</p>", "resetUrl=...");
        service.processQueue();

        org.mockito.Mockito.verifyNoInteractions(sender);
        assertEquals(0, service.queuedCount());
    }
}
