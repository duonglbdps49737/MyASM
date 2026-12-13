package poly.asmjav203.model;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Getter;

@Getter
public class BookingDetail {
    private final BookingRecord booking;
    private final Integer durationMinutes;
    private final LocalDateTime updatedAt;
    private final List<BookingStatusHistoryEntry> history;

    public BookingDetail(
            BookingRecord booking,
            Integer durationMinutes,
            LocalDateTime updatedAt,
            List<BookingStatusHistoryEntry> history) {
        this.booking = booking;
        this.durationMinutes = durationMinutes;
        this.updatedAt = updatedAt;
        this.history = history == null ? List.of() : List.copyOf(history);
    }
}
