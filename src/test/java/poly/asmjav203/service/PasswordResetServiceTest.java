package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.PasswordResetTokenEntity;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.PasswordResetTokenRepository;

class PasswordResetServiceTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC);

    private AccountRepository accountRepository;
    private PasswordResetTokenRepository tokenRepository;
    private PasswordEncoder passwordEncoder;
    private MailService mailService;
    private NotificationService notificationService;
    private PasswordResetService resetService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        tokenRepository = mock(PasswordResetTokenRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        mailService = mock(MailService.class);
        notificationService = mock(NotificationService.class);
        resetService = new PasswordResetService(
                accountRepository,
                tokenRepository,
                passwordEncoder,
                mailService,
                notificationService,
                "http://localhost:8080/",
                15,
                FIXED_CLOCK);
    }

    @Test
    @DisplayName("TC-AUTH-026 — Lưu mã khôi phục mật khẩu dạng băm SHA-256 hạn 15 phút và xếp lịch gửi email")
    @Tag("smoke")
    void requestReset_existingAccount_hashesTokenAndQueuesEmail() {
        AccountEntity account = new AccountEntity();
        account.setId(7L);
        account.setEmail("student@example.test");
        account.setFullName("Sinh viên <A>");
        when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(account));

        resetService.requestReset("  STUDENT@Example.Test ");

        verify(tokenRepository).deleteUnusedByAccountId(7L);
        ArgumentCaptor<PasswordResetTokenEntity> tokenCaptor = ArgumentCaptor.forClass(PasswordResetTokenEntity.class);
        verify(tokenRepository).save(tokenCaptor.capture());

        PasswordResetTokenEntity saved = tokenCaptor.getValue();
        assertEquals(64, saved.getTokenHash().length());
        assertEquals(LocalDateTime.of(2026, 12, 12, 10, 15), saved.getExpiresAt());

        ArgumentCaptor<String> plainCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> devCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailService).push(
                eq("student@example.test"),
                anyString(),
                plainCaptor.capture(),
                htmlCaptor.capture(),
                devCaptor.capture());

        assertTrue(plainCaptor.getValue().contains("http://localhost:8080/reset-password?token="));
        assertTrue(htmlCaptor.getValue().contains("Sinh viên &lt;A&gt;"));
        String resetUrl = devCaptor.getValue().replace("resetUrl=", "");
        assertTrue(resetUrl.startsWith("http://localhost:8080/reset-password?token="));
        String rawToken = resetUrl.substring(resetUrl.indexOf("token=") + 6);
        assertNotEquals(rawToken, saved.getTokenHash());
        assertEquals(PasswordResetService.sha256Hex(rawToken), saved.getTokenHash());
    }

    @Test
    @DisplayName("TC-AUTH-027 — Chống dò email tồn tại: không tạo mã và không gửi email nếu tài khoản không có")
    @Tag("regression")
    void requestReset_unknownEmail_doesNotCreateTokenOrSendMail() {
        when(accountRepository.findByEmail("ghost@example.test")).thenReturn(Optional.empty());

        resetService.requestReset("ghost@example.test");

        verify(tokenRepository, never()).save(any());
        verify(mailService, never()).push(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-AUTH-029 — Đổi mật khẩu bằng mã khôi phục hợp lệ, khóa mã đã dùng và gửi thông báo")
    @Tag("smoke")
    void resetPassword_validToken_updatesPasswordMarksUsedAndNotifies() {
        AccountEntity account = new AccountEntity();
        account.setId(7L);
        account.setEmail("student@example.test");
        account.setPasswordHash("old-hash");

        String rawToken = "valid-raw-token";
        PasswordResetTokenEntity token = new PasswordResetTokenEntity();
        token.setId(1L);
        token.setAccount(account);
        token.setTokenHash(PasswordResetService.sha256Hex(rawToken));
        token.setExpiresAt(LocalDateTime.of(2026, 12, 12, 10, 10));
        when(tokenRepository.findByTokenHash(token.getTokenHash())).thenReturn(Optional.of(token));

        boolean updated = resetService.resetPassword(rawToken, "NewPass123!");

        assertTrue(updated);
        assertTrue(passwordEncoder.matches("NewPass123!", account.getPasswordHash()));
        assertNotNull(token.getUsedAt());
        verify(accountRepository).save(account);
        verify(tokenRepository).save(token);
        verify(notificationService).notifyAccount(
                eq(7L), eq("PASSWORD_RESET"), contains("đặt lại"), contains("reset"), eq("/home/index"));
    }

    @Test
    @DisplayName("TC-AUTH-030 — Từ chối mã khôi phục mật khẩu đã hết hạn 15 phút hoặc đã sử dụng")
    @Tag("regression")
    void resetPassword_expiredOrUsedToken_returnsFalse() {
        String expiredRaw = "expired-token";
        PasswordResetTokenEntity expired = new PasswordResetTokenEntity();
        expired.setTokenHash(PasswordResetService.sha256Hex(expiredRaw));
        expired.setExpiresAt(LocalDateTime.of(2026, 12, 12, 9, 59));
        when(tokenRepository.findByTokenHash(expired.getTokenHash())).thenReturn(Optional.of(expired));

        String usedRaw = "used-token";
        PasswordResetTokenEntity used = new PasswordResetTokenEntity();
        used.setTokenHash(PasswordResetService.sha256Hex(usedRaw));
        used.setExpiresAt(LocalDateTime.of(2026, 12, 12, 10, 15));
        used.setUsedAt(LocalDateTime.of(2026, 12, 12, 9, 55));
        when(tokenRepository.findByTokenHash(used.getTokenHash())).thenReturn(Optional.of(used));

        assertFalse(resetService.isTokenValid(expiredRaw));
        assertFalse(resetService.isTokenValid(usedRaw));
        assertFalse(resetService.resetPassword(expiredRaw, "NewPass123!"));
        assertFalse(resetService.resetPassword(usedRaw, "NewPass123!"));
        verify(accountRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-AUTH-031 — Tác vụ tự động dọn dẹp các mã khôi phục hết hạn hoặc đã dùng")
    @Tag("regression")
    void purgeExpiredTokens_delegatesWithCurrentUtcTime() {
        resetService.purgeExpiredTokens();

        verify(tokenRepository).purgeExpiredOrUsed(LocalDateTime.of(2026, 12, 12, 10, 0));
    }
}
