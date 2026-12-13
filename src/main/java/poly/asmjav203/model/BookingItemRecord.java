package poly.asmjav203.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Value;

@Value
public class BookingItemRecord {
    Long id;
    String packageName;
    String consultantName;
    BigDecimal price;
    Integer durationMinutes;
    LocalDate preferredDate;
    String preferredTime;
    String note;
}
