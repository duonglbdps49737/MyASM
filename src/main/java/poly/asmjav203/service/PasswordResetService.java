package poly.asmjav203.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.MessageSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.PasswordResetTokenEntity;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.PasswordResetTokenRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Texts;

/**
 * Handles one-time password reset tokens (SHA-256 hashed in DB, 15-minute expiry, anti-enumeration)
 * and background cleanup via {@code @Scheduled}.
 */
@Service
public class PasswordResetService {
    private static final Logger logger = LoggerFactory.getLogger(PasswordResetService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final NotificationService notificationService;
    private final TemplateEngine templateEngine;
    private final MessageSource messageSource;
    private final String configuredBaseUrl;
    private final int tokenTtlMinutes;
    private final Clock clock;

    @Autowired
    public PasswordResetService(
            AccountRepository accountRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            MailService mailService,
            NotificationService notificationService,
            TemplateEngine templateEngine,
            MessageSource messageSource,
            @Value("${app.base-url:http://localhost:8080}") String configuredBaseUrl,
            @Value("${app.security.reset-password.token-ttl-minutes:15}") int tokenTtlMinutes) {
        this(
                accountRepository,
                tokenRepository,
                passwordEncoder,
                mailService,
                notificationService,
                templateEngine,
                messageSource,
                configuredBaseUrl,
                tokenTtlMinutes,
                Clock.systemUTC());
    }

    PasswordResetService(
            AccountRepository accountRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            MailService mailService,
            NotificationService notificationService,
            String configuredBaseUrl,
            int tokenTtlMinutes,
            Clock clock) {
        this(
                accountRepository,
                tokenRepository,
                passwordEncoder,
                mailService,
                notificationService,
                null,
                null,
                configuredBaseUrl,
                tokenTtlMinutes,
                clock);
    }

    PasswordResetService(
            AccountRepository accountRepository,
            PasswordResetTokenRepository tokenRepository,
            PasswordEncoder passwordEncoder,
            MailService mailService,
            NotificationService notificationService,
            TemplateEngine templateEngine,
            MessageSource messageSource,
            String configuredBaseUrl,
            int tokenTtlMinutes,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
        this.notificationService = notificationService;
        this.templateEngine = templateEngine;
        this.messageSource = messageSource;
        this.configuredBaseUrl = normalizeBaseUrl(configuredBaseUrl);
        this.tokenTtlMinutes = Math.max(1, tokenTtlMinutes);
        this.clock = clock;
    }

    /**
     * Creates a one-time reset token and queues the reset email when the account exists.
     * Silently succeeds when the email is unknown so callers cannot enumerate registered accounts.
     */
    @Transactional
    public void requestReset(String email) {
        String normalizedEmail = AccountService.normalizeEmail(email);
        if (normalizedEmail.isEmpty()) {
            return;
        }
        Optional<AccountEntity> accountOpt = accountRepository.findByEmail(normalizedEmail);
        if (accountOpt.isEmpty()) {
            return;
        }
        AccountEntity account = accountOpt.get();
        tokenRepository.deleteUnusedByAccountId(account.getId());

        String rawToken = generateRawToken();
        LocalDateTime nowUtc = nowUtc();

        PasswordResetTokenEntity entity = new PasswordResetTokenEntity();
        entity.setAccount(account);
        entity.setTokenHash(sha256Hex(rawToken));
        entity.setExpiresAt(nowUtc.plusMinutes(tokenTtlMinutes));
        tokenRepository.save(entity);

        String resetUrl = configuredBaseUrl + "/reset-password?token=" + rawToken;
        enqueueResetEmail(account, resetUrl);
    }

    @Transactional(readOnly = true)
    public boolean isTokenValid(String rawToken) {
        String trimmed = Texts.trimToEmpty(rawToken);
        if (trimmed.isEmpty()) {
            return false;
        }
        LocalDateTime nowUtc = nowUtc();
        return tokenRepository.findByTokenHash(sha256Hex(trimmed))
                .map(token -> token.isValidAt(nowUtc))
                .orElse(false);
    }

    /**
     * Resets the password if the token is valid, unused and not expired.
     * Updating {@code password_hash} also automatically invalidates any active Remember-Me cookies.
     */
    @Transactional
    public boolean resetPassword(String rawToken, String newRawPassword) {
        String trimmed = Texts.trimToEmpty(rawToken);
        if (trimmed.isEmpty() || !AccountService.passwordFitsBcrypt(newRawPassword)) {
            return false;
        }
        LocalDateTime nowUtc = nowUtc();
        Optional<PasswordResetTokenEntity> tokenOpt = tokenRepository.findByTokenHash(sha256Hex(trimmed));
        if (tokenOpt.isEmpty() || !tokenOpt.get().isValidAt(nowUtc)) {
            return false;
        }

        PasswordResetTokenEntity token = tokenOpt.get();
        AccountEntity account = token.getAccount();
        account.setPasswordHash(passwordEncoder.encode(newRawPassword));
        accountRepository.save(account);

        token.setUsedAt(nowUtc);
        tokenRepository.save(token);

        notificationService.notifyAccount(
                account.getId(),
                "PASSWORD_RESET",
                "Mật khẩu tài khoản của bạn vừa được đặt lại thành công.",
                "Your account password was successfully reset.",
                "/home/index");
        return true;
    }

    /** Periodically removes expired or already-used password reset tokens. */
    @Scheduled(fixedDelayString = "${app.security.reset-password.cleanup-ms:3600000}")
    @Transactional
    public void purgeExpiredTokens() {
        int removed = tokenRepository.purgeExpiredOrUsed(nowUtc());
        if (removed > 0) {
            logger.info("Purged {} expired or used password reset tokens.", removed);
        }
    }

    static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", exception);
        }
    }

    private void enqueueResetEmail(AccountEntity account, String resetUrl) {
        String language = Languages.current();
        boolean english = Languages.isEnglish(language);
        Locale locale = Locale.forLanguageTag(english ? Languages.EN : Languages.VI);

        String subject = resolveMessage(
                "mail.reset.subject",
                locale,
                english ? "Reset your CareerPath password" : "Đặt lại mật khẩu tài khoản CareerPath");
        String plainText = buildPlainTextBody(account, resetUrl, english);
        String htmlBody = renderHtmlBody(account, resetUrl, locale, english);
        mailService.push(account.getEmail(), subject, plainText, htmlBody, "resetUrl=" + resetUrl);
    }

    private String renderHtmlBody(AccountEntity account, String resetUrl, Locale locale, boolean english) {
        if (templateEngine != null) {
            Context context = new Context(locale);
            context.setVariable("lang", english ? Languages.EN : Languages.VI);
            context.setVariable("fullName", account.getFullName());
            context.setVariable("accountEmail", account.getEmail());
            context.setVariable("resetUrl", resetUrl);
            context.setVariable("ttlMinutes", tokenTtlMinutes);
            return templateEngine.process("mail/password-reset", context);
        }
        String safeName = HtmlUtils.htmlEscape(account.getFullName(), StandardCharsets.UTF_8.name());
        String safeUrl = HtmlUtils.htmlEscape(resetUrl, StandardCharsets.UTF_8.name());
        return english
                ? "<p>Hello " + safeName + ",</p>"
                        + "<p>Click the link below to set a new password (valid for " + tokenTtlMinutes + " minutes):</p>"
                        + "<p><a href=\"" + safeUrl + "\">" + safeUrl + "</a></p>"
                        + "<p>If you did not request this, you can safely ignore this email.</p>"
                : "<p>Xin chào " + safeName + ",</p>"
                        + "<p>Nhấn vào liên kết dưới đây để đặt lại mật khẩu mới (hiệu lực " + tokenTtlMinutes + " phút):</p>"
                        + "<p><a href=\"" + safeUrl + "\">" + safeUrl + "</a></p>"
                        + "<p>Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email.</p>";
    }

    private String buildPlainTextBody(AccountEntity account, String resetUrl, boolean english) {
        if (english) {
            return "Hello " + account.getFullName() + ",\n\n"
                    + "We received a request to reset the password for your CareerPath account (" + account.getEmail() + ").\n"
                    + "Open the link below within " + tokenTtlMinutes + " minutes (single-use):\n"
                    + resetUrl + "\n\n"
                    + "If you did not request this, you can safely ignore this email.\n"
                    + "-- CareerPath Booking Portal";
        }
        return "Xin chào " + account.getFullName() + ",\n\n"
                + "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản CareerPath (" + account.getEmail() + ").\n"
                + "Mở liên kết sau trong vòng " + tokenTtlMinutes + " phút (chỉ dùng một lần):\n"
                + resetUrl + "\n\n"
                + "Nếu bạn không thực hiện yêu cầu này, hãy bỏ qua email này.\n"
                + "-- CareerPath Booking Portal";
    }

    private String resolveMessage(String key, Locale locale, String fallback) {
        if (messageSource == null) {
            return fallback;
        }
        return messageSource.getMessage(key, null, fallback, locale);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String normalizeBaseUrl(String baseUrl) {
        String trimmed = Texts.trimToEmpty(baseUrl);
        if (trimmed.isEmpty()) {
            return "http://localhost:8080";
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private LocalDateTime nowUtc() {
        return LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
    }
}
