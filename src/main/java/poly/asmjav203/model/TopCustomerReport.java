package poly.asmjav203.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Value;

@Value
public class TopCustomerReport {
    long accountId;
    String email;
    String fullName;
    long bookingCount;
    BigDecimal totalSpent;
    LocalDateTime firstBookingAt;
    LocalDateTime latestBookingAt;
}
