package poly.asmjav203.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Value;

@Value
public class AdminReportOverview {
    ReportStatusScope statusScope;
    LocalDate fromDate;
    LocalDate toDate;
    BigDecimal totalRevenue;
    long totalSessions;
    int activeCategoriesCount;
    int activeConsultantsCount;
    List<CategoryRevenueReport> revenueByCategory;
    List<TopCustomerReport> topCustomers;
    List<ConsultantPerformanceReport> consultantPerformance;
}
