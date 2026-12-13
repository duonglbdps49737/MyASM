package poly.asmjav203.model;

import java.math.BigDecimal;
import lombok.Value;

@Value
public class CartItem {
    long id;
    int packageId;
    int consultantId;
    String name;
    String image;
    String categoryName;
    String consultantName;
    BigDecimal price;
    int durationMinutes;
    boolean active;
}
