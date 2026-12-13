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
    @DisplayName("Chế độ dev (chưa cấu hình SMTP) vẫn rút sạch hàng đợi và ghi log an toàn")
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
    @DisplayName("Khi có cấu hình SMTP và JavaMailSender thì gửi MimeMessage qua hàng đợi nền")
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
    @DisplayName("Khi bật SMTP auth nhưng thiếu mật khẩu thì fallback về log dev an toàn")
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
