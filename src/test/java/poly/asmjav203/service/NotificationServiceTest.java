package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import poly.asmjav203.entity.NotificationEntity;
import poly.asmjav203.model.NotificationItem;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.NotificationRepository;

class NotificationServiceTest {
    @Test
    @DisplayName("TC-NOTIF-002 — Đánh dấu đã đọc 1 thông báo chỉ cho phép đúng chủ sở hữu")
    void markReadAndGetTargetUrl_checksOwnershipAndMarksRead() {
        NotificationRepository repository = mock(NotificationRepository.class);
        AccountRepository accountRepository = mock(AccountRepository.class);
        NotificationService service = new NotificationService(repository, accountRepository);

        NotificationEntity owned = new NotificationEntity();
        owned.setId(10L);
        owned.setTargetUrl("/booking/list");
        when(repository.findByIdAndAccountEmail(10L, "student@example.test")).thenReturn(Optional.of(owned));
        when(repository.findByIdAndAccountEmail(10L, "other@example.test")).thenReturn(Optional.empty());

        Optional<String> ownerResult = service.markReadAndGetTargetUrl(10L, "student@example.test");
        Optional<String> otherResult = service.markReadAndGetTargetUrl(10L, "other@example.test");

        assertEquals(Optional.of("/booking/list"), ownerResult);
        assertTrue(otherResult.isEmpty());
        verify(repository).markRead(10L);
    }

    @Test
    @DisplayName("TC-NOTIF-005 — Hiển thị mốc thời gian tương đối chuẩn song ngữ Việt–Anh")
    void formatTimeAgo_viAndEn_returnsExpectedText() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 12, 10, 0);
        assertEquals("Vừa xong", NotificationService.formatTimeAgo(now.minusSeconds(20), now, false));
        assertEquals("Just now", NotificationService.formatTimeAgo(now.minusSeconds(20), now, true));
        assertEquals("5 phút trước", NotificationService.formatTimeAgo(now.minusMinutes(5), now, false));
        assertEquals("2 hours ago", NotificationService.formatTimeAgo(now.minusHours(2), now, true));
        assertEquals("3 ngày trước", NotificationService.formatTimeAgo(now.minusDays(3), now, false));
    }

    @Test
    @DisplayName("TC-NOTIF-004 — Chặn các đường dẫn ngoài hệ thống độc hại (Open Redirect) và đưa về Trang chủ")
    void sanitizeTargetUrl_rejectsExternalUrls() {
        assertEquals("/home/index", NotificationService.sanitizeTargetUrl(null));
        assertEquals("/home/index", NotificationService.sanitizeTargetUrl("https://evil.test"));
        assertEquals("/home/index", NotificationService.sanitizeTargetUrl("//evil.test/a"));
        assertEquals("/home/index", NotificationService.sanitizeTargetUrl("/\\evil.test"));
        assertEquals("/home/index", NotificationService.sanitizeTargetUrl("/booking/list\r\nX-Injected: 1"));
        assertEquals("/admin/bookings/5", NotificationService.sanitizeTargetUrl("/admin/bookings/5"));
    }

    @Test
    @DisplayName("TC-NOTIF-005 — Hiển thị nội dung thông báo theo đúng ngôn ngữ Việt–Anh đang chọn")
    void findRecentByEmail_mapsLocalizedNotification() {
        NotificationRepository repository = mock(NotificationRepository.class);
        AccountRepository accountRepository = mock(AccountRepository.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-12T10:10:00Z"), ZoneOffset.UTC);
        NotificationService service = new NotificationService(repository, accountRepository, fixedClock);

        NotificationEntity entity = new NotificationEntity();
        entity.setId(1L);
        entity.setType("BOOKING_CREATED");
        entity.setTitleVi("Có lịch hẹn mới");
        entity.setTitleEn("New booking received");
        entity.setTargetUrl("/admin/bookings/9");
        entity.setRead(false);
        entity.setCreatedAt(LocalDateTime.of(2026, 12, 12, 10, 5));

        when(repository.findByAccountEmailOrderByCreatedAtDescIdDesc(
                "admin@example.test", PageRequest.of(0, NotificationService.RECENT_LIMIT)))
                .thenReturn(List.of(entity));

        List<NotificationItem> enItems = service.findRecentByEmail("admin@example.test", "en");

        assertEquals(1, enItems.size());
        assertEquals("New booking received", enItems.get(0).getMessage());
        assertEquals("5 minutes ago", enItems.get(0).getTimeAgo());
        assertFalse(enItems.get(0).isRead());
        verify(repository, never()).markRead(anyLong());
    }
}
