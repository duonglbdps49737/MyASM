package poly.asmjav203.model;

import java.math.BigDecimal;
import lombok.Value;

@Value
public class ConsultantPerformanceReport {
    int consultantId;
    String consultantCode;
    String fullName;
    String specialty;
    long sessionCount;
    BigDecimal totalRevenue;
    int sessionSharePercent;
}
