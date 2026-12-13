package poly.asmjav203.model;

import java.time.LocalDateTime;
import lombok.Value;

@Value
public class BookingStatusHistoryEntry {
    Long id;
    String fromStatus;
    String toStatus;
    String changedByEmail;
    String changedByName;
    LocalDateTime changedAt;
    String note;
}
