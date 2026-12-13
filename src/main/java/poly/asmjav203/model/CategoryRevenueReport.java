package poly.asmjav203.model;

import java.math.BigDecimal;
import lombok.Value;

@Value
public class CategoryRevenueReport {
    int categoryId;
    String categoryCode;
    String categoryName;
    long bookingCount;
    BigDecimal totalRevenue;
    BigDecimal maxPrice;
    BigDecimal minPrice;
    BigDecimal averagePrice;
    int revenueSharePercent;
}
