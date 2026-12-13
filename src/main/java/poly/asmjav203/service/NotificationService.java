package poly.asmjav203.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.NotificationEntity;
import poly.asmjav203.model.NotificationItem;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.NotificationRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Texts;

@Service
public class NotificationService {
    static final int RECENT_LIMIT = 15;
    private static final int MAX_TITLE_LENGTH = 300;
    private static final String SAFE_DEFAULT_URL = "/home/index";

    private final NotificationRepository notificationRepository;
    private final AccountRepository accountRepository;
    private final Clock clock;

    @Autowired
    public NotificationService(NotificationRepository notificationRepository, AccountRepository accountRepository) {
        this(notificationRepository, accountRepository, Clock.systemUTC());
    }

    NotificationService(
            NotificationRepository notificationRepository, AccountRepository accountRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.accountRepository = accountRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<NotificationItem> findRecentByEmail(String email, String language) {
        if (isBlank(email)) {
            return List.of();
        }
        boolean english = Languages.isEnglish(language);
        LocalDateTime nowUtc = LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
        return notificationRepository
                .findByAccountEmailOrderByCreatedAtDescIdDesc(email, PageRequest.of(0, RECENT_LIMIT))
                .stream()
                .map(entity -> toItem(entity, english, nowUtc))
                .toList();
    }

    @Transactional(readOnly = true)
    public long countUnreadByEmail(String email) {
        return isBlank(email) ? 0 : notificationRepository.countByAccountEmailAndReadFalse(email);
    }

    @Transactional
    public Optional<String> markReadAndGetTargetUrl(long notificationId, String email) {
        if (isBlank(email)) {
            return Optional.empty();
        }
        Optional<NotificationEntity> found = notificationRepository.findByIdAndAccountEmail(notificationId, email);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        notificationRepository.markRead(notificationId);
        return Optional.of(sanitizeTargetUrl(found.get().getTargetUrl()));
    }

    @Transactional
    public void markAllRead(String email) {
        if (!isBlank(email)) {
            notificationRepository.markAllReadByEmail(email);
        }
    }

    @Transactional
    public void notifyAccount(long accountId, String type, String titleVi, String titleEn, String targetUrl) {
        notificationRepository.save(buildEntity(
                accountRepository.getReferenceById(accountId), type, titleVi, titleEn, targetUrl));
    }

    @Transactional
    public void notifyRole(String roleCode, String type, String titleVi, String titleEn, String targetUrl) {
        List<AccountEntity> recipients = accountRepository.findAllByRoleCode(roleCode);
        if (recipients.isEmpty()) {
            return;
        }
        List<NotificationEntity> batch = recipients.stream()
                .map(account -> buildEntity(account, type, titleVi, titleEn, targetUrl))
                .toList();
        notificationRepository.saveAll(batch);
    }

    /** Allows only local absolute paths (no scheme, no {@code //host}, no backslash or control characters). */
    public static String sanitizeTargetUrl(String targetUrl) {
        if (targetUrl == null || !targetUrl.startsWith("/") || targetUrl.startsWith("//")
                || targetUrl.indexOf('\\') >= 0
                || targetUrl.chars().anyMatch(ch -> ch <= 0x1F || ch == 0x7F)) {
            return SAFE_DEFAULT_URL;
        }
        return targetUrl;
    }

    static String formatTimeAgo(LocalDateTime createdAt, LocalDateTime nowUtc, boolean english) {
        long minutes = createdAt == null || nowUtc == null
                ? 0
                : Math.max(0, Duration.between(createdAt, nowUtc).toMinutes());
        if (minutes < 1) {
            return english ? "Just now" : "Vừa xong";
        }
        if (minutes < 60) {
            return ago(minutes, english, "minute", "phút");
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return ago(hours, english, "hour", "giờ");
        }
        long days = hours / 24;
        if (days < 30) {
            return ago(days, english, "day", "ngày");
        }
        long months = days / 30;
        if (months < 12) {
            return ago(months, english, "month", "tháng");
        }
        return ago(Math.max(1, months / 12), english, "year", "năm");
    }

    private static NotificationEntity buildEntity(
            AccountEntity account, String type, String titleVi, String titleEn, String targetUrl) {
        NotificationEntity entity = new NotificationEntity();
        entity.setAccount(account);
        entity.setType(type);
        entity.setTitleVi(Texts.truncate(titleVi, MAX_TITLE_LENGTH));
        entity.setTitleEn(Texts.truncate(titleEn, MAX_TITLE_LENGTH));
        entity.setTargetUrl(sanitizeTargetUrl(targetUrl));
        entity.setRead(false);
        return entity;
    }

    private static String ago(long amount, boolean english, String unitEn, String unitVi) {
        return english
                ? amount + " " + unitEn + (amount == 1 ? "" : "s") + " ago"
                : amount + " " + unitVi + " trước";
    }

    private static NotificationItem toItem(NotificationEntity entity, boolean english, LocalDateTime nowUtc) {
        String message = english ? entity.getTitleEn() : entity.getTitleVi();
        if (message == null || message.isBlank()) {
            message = entity.getTitleVi();
        }
        return new NotificationItem(
                entity.getId(),
                entity.getType(),
                message,
                sanitizeTargetUrl(entity.getTargetUrl()),
                entity.isRead(),
                entity.getCreatedAt(),
                formatTimeAgo(entity.getCreatedAt(), nowUtc, english));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
