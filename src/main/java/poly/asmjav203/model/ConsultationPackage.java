package poly.asmjav203.model;

import java.math.BigDecimal;
import lombok.Value;

@Value
public class ConsultationPackage {
    Integer id;
    String name;
    String image;
    ConsultationCategory category;
    Consultant consultant;
    BigDecimal price;
    Integer durationMinutes;
    boolean active;
    String description;
    boolean featured;
    Integer bookingCount;
}
