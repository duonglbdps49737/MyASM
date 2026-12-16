package poly.asmjav203.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConsultationTimeSlotTest {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static Clock fixedVnClock(int year, int month, int day, int hour, int minute, int second) {
        return Clock.fixed(
                LocalDateTime.of(year, month, day, hour, minute, second).atZone(VN_ZONE).toInstant(),
                VN_ZONE);
    }

    @Test
    @DisplayName("TC-BOOK-004 — Nhận diện đúng 3 khung giờ tư vấn cố định và từ chối chuỗi giờ sai")
    void fromLabel_mapsValidAndInvalidLabels() {
        assertEquals(Optional.of(ConsultationTimeSlot.MORNING), ConsultationTimeSlot.fromLabel("09:00–11:00"));
        assertEquals(
                Optional.of(ConsultationTimeSlot.EARLY_AFTERNOON),
                ConsultationTimeSlot.fromLabel("13:00–15:00"));
        assertEquals(
                Optional.of(ConsultationTimeSlot.LATE_AFTERNOON),
                ConsultationTimeSlot.fromLabel("15:00–17:00"));

        assertEquals(LocalTime.of(9, 0), ConsultationTimeSlot.MORNING.getStartTime());
        assertEquals(LocalTime.of(11, 0), ConsultationTimeSlot.MORNING.getEndTime());
        assertEquals(LocalTime.of(13, 0), ConsultationTimeSlot.EARLY_AFTERNOON.getStartTime());
        assertEquals(LocalTime.of(15, 0), ConsultationTimeSlot.EARLY_AFTERNOON.getEndTime());
        assertEquals(LocalTime.of(15, 0), ConsultationTimeSlot.LATE_AFTERNOON.getStartTime());
        assertEquals(LocalTime.of(17, 0), ConsultationTimeSlot.LATE_AFTERNOON.getEndTime());

        assertTrue(ConsultationTimeSlot.fromLabel(null).isEmpty());
        assertTrue(ConsultationTimeSlot.fromLabel("").isEmpty());
        assertTrue(ConsultationTimeSlot.fromLabel("09:00-11:00").isEmpty());
        assertTrue(ConsultationTimeSlot.fromLabel("18:00–20:00").isEmpty());
        assertEquals(Set.of("09:00–11:00", "13:00–15:00", "15:00–17:00"), ConsultationTimeSlot.labels());
        assertEquals(ConsultationTimeSlot.labels(), BookingScheduleForm.TIME_SLOTS);
    }

    @Test
    @DisplayName("TC-BOOK-004 — Xác định đúng mốc quá giờ trong ngày hôm nay theo giờ Việt Nam (trước/đúng/sau mốc)")
    void isPast_handlesTodayBoundaries() {
        LocalDate today = LocalDate.of(2026, 12, 15);

        Clock beforeMorning = fixedVnClock(2026, 12, 15, 8, 59, 59);
        assertFalse(ConsultationTimeSlot.MORNING.isPast(today, beforeMorning));
        assertFalse(ConsultationTimeSlot.EARLY_AFTERNOON.isPast(today, beforeMorning));
        assertFalse(ConsultationTimeSlot.LATE_AFTERNOON.isPast(today, beforeMorning));

        Clock atMorningStart = fixedVnClock(2026, 12, 15, 9, 0, 0);
        assertTrue(ConsultationTimeSlot.MORNING.isPast(today, atMorningStart));
        assertFalse(ConsultationTimeSlot.EARLY_AFTERNOON.isPast(today, atMorningStart));
        assertFalse(ConsultationTimeSlot.LATE_AFTERNOON.isPast(today, atMorningStart));

        Clock afterMorningStart = fixedVnClock(2026, 12, 15, 9, 0, 1);
        assertTrue(ConsultationTimeSlot.MORNING.isPast(today, afterMorningStart));

        Clock atEarlyAfternoon = fixedVnClock(2026, 12, 15, 13, 0, 0);
        assertTrue(ConsultationTimeSlot.MORNING.isPast(today, atEarlyAfternoon));
        assertTrue(ConsultationTimeSlot.EARLY_AFTERNOON.isPast(today, atEarlyAfternoon));
        assertFalse(ConsultationTimeSlot.LATE_AFTERNOON.isPast(today, atEarlyAfternoon));

        Clock afterLateAfternoon = fixedVnClock(2026, 12, 15, 15, 30, 0);
        assertTrue(ConsultationTimeSlot.LATE_AFTERNOON.isPast(today, afterLateAfternoon));
    }

    @Test
    @DisplayName("TC-BOOK-004 — Ngày quá khứ luôn tính là quá giờ, ngày tương lai luôn mở đủ 3 ca")
    void isPast_handlesPastAndFutureDates() {
        Clock clock = fixedVnClock(2026, 12, 15, 16, 0, 0);
        LocalDate yesterday = LocalDate.of(2026, 12, 14);
        LocalDate tomorrow = LocalDate.of(2026, 12, 16);

        assertTrue(ConsultationTimeSlot.LATE_AFTERNOON.isPast(yesterday, clock));
        assertFalse(ConsultationTimeSlot.MORNING.isPast(tomorrow, clock));
        assertFalse(ConsultationTimeSlot.isPastLabel(tomorrow, "09:00–11:00", clock));
        assertTrue(ConsultationTimeSlot.isPastLabel(LocalDate.of(2026, 12, 15), "15:00–17:00", clock));
        assertFalse(ConsultationTimeSlot.isPastLabel(LocalDate.of(2026, 12, 15), "invalid", clock));
    }
}
