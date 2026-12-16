package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.model.AdminReportOverview;
import poly.asmjav203.model.ReportStatusScope;
import poly.asmjav203.repository.BookingItemRepository;
import poly.asmjav203.repository.BookingItemRepository.CategoryRevenueProjection;
import poly.asmjav203.repository.BookingItemRepository.ConsultantReportProjection;
import poly.asmjav203.repository.BookingItemRepository.TopCustomerProjection;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;

class AdminReportServiceTest {
    private BookingItemRepository bookingItemRepository;
    private CategoryRepository categoryRepository;
    private ConsultantRepository consultantRepository;
    private AdminReportService reportService;

    @BeforeEach
    void setUp() {
        bookingItemRepository = mock(BookingItemRepository.class);
        categoryRepository = mock(CategoryRepository.class);
        consultantRepository = mock(ConsultantRepository.class);
        reportService = new AdminReportService(bookingItemRepository, categoryRepository, consultantRepository);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("TC-REP-003 — Báo cáo hiển thị đúng ngôn ngữ, tính tỷ trọng % và tự sửa khi chọn ngày bị ngược")
    @Tag("smoke")
    void buildOverview_aggregatesLocalizedMetricsAndNormalizesInvertedDates() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("en"));

        CategoryEntity career = new CategoryEntity();
        career.setId(1);
        career.setCode("career");
        career.upsertTranslation("vi", "Định hướng nghề nghiệp", "");
        career.upsertTranslation("en", "Career guidance", "");

        ConsultantEntity cv = new ConsultantEntity();
        cv.setId(2);
        cv.setCode("consultant-01");
        cv.setFullName("Nguyễn Minh Anh");
        cv.upsertTranslation("vi", "Hướng nghiệp", "");
        cv.upsertTranslation("en", "Career coaching", "");

        CategoryRevenueProjection catRow = mock(CategoryRevenueProjection.class);
        when(catRow.getCategoryId()).thenReturn(1);
        when(catRow.getCategoryCode()).thenReturn("career");
        when(catRow.getBookingCount()).thenReturn(3L);
        when(catRow.getTotalRevenue()).thenReturn(new BigDecimal("1200000"));
        when(catRow.getMaxPrice()).thenReturn(new BigDecimal("500000"));
        when(catRow.getMinPrice()).thenReturn(new BigDecimal("300000"));
        when(catRow.getAvgPrice()).thenReturn(400000.4);

        TopCustomerProjection custRow = mock(TopCustomerProjection.class);
        when(custRow.getAccountId()).thenReturn(5L);
        when(custRow.getEmail()).thenReturn("student@example.test");
        when(custRow.getFullName()).thenReturn("Nguyễn Văn A");
        when(custRow.getBookingCount()).thenReturn(2L);
        when(custRow.getTotalSpent()).thenReturn(new BigDecimal("900000"));
        when(custRow.getFirstBookingAt()).thenReturn(LocalDateTime.of(2026, 12, 1, 9, 0));
        when(custRow.getLatestBookingAt()).thenReturn(LocalDateTime.of(2026, 12, 10, 14, 30));

        ConsultantReportProjection cvRow = mock(ConsultantReportProjection.class);
        when(cvRow.getConsultantId()).thenReturn(2);
        when(cvRow.getConsultantCode()).thenReturn("consultant-01");
        when(cvRow.getFullName()).thenReturn("Nguyễn Minh Anh");
        when(cvRow.getSessionCount()).thenReturn(3L);
        when(cvRow.getTotalRevenue()).thenReturn(new BigDecimal("1200000"));

        LocalDate earlier = LocalDate.of(2026, 12, 1);
        LocalDate later = LocalDate.of(2026, 12, 15);
        when(bookingItemRepository.summarizeRevenueByCategory(
                        eq(ReportStatusScope.CONFIRMED.getStatusCodes()),
                        eq(earlier.atStartOfDay()),
                        eq(later.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(catRow));
        when(bookingItemRepository.findTopCustomers(
                        eq(ReportStatusScope.CONFIRMED.getStatusCodes()),
                        eq(earlier.atStartOfDay()),
                        eq(later.plusDays(1).atStartOfDay()),
                        eq(PageRequest.of(0, 10))))
                .thenReturn(List.of(custRow));
        when(bookingItemRepository.summarizeByConsultant(
                        eq(ReportStatusScope.CONFIRMED.getStatusCodes()),
                        eq(earlier.atStartOfDay()),
                        eq(later.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(cvRow));
        when(categoryRepository.findAllByOrderByIdAsc()).thenReturn(List.of(career));
        when(consultantRepository.findAllByOrderByIdAsc()).thenReturn(List.of(cv));

        // Intentionally pass inverted dates (later, earlier)
        AdminReportOverview overview = reportService.buildOverview(ReportStatusScope.CONFIRMED, later, earlier);

        assertEquals(earlier, overview.getFromDate());
        assertEquals(later, overview.getToDate());
        assertEquals(new BigDecimal("1200000"), overview.getTotalRevenue());
        assertEquals(3L, overview.getTotalSessions());
        assertEquals("Career guidance", overview.getRevenueByCategory().get(0).getCategoryName());
        assertEquals(new BigDecimal("400000"), overview.getRevenueByCategory().get(0).getAveragePrice());
        assertEquals(100, overview.getRevenueByCategory().get(0).getRevenueSharePercent());
        assertEquals("Career coaching", overview.getConsultantPerformance().get(0).getSpecialty());
        assertEquals(100, overview.getConsultantPerformance().get(0).getSessionSharePercent());
    }

    @Test
    @DisplayName("TC-REP-005, TC-REP-006 — Xuất CSV tiếng Việt (UTF-8 BOM), chống công thức Excel độc hại và chặn mục lạ")
    @Tag("regression")
    void exportCsv_neutralizesFormulaInjectionAndRejectsUnknownSection() {
        TopCustomerProjection dangerousCustomer = mock(TopCustomerProjection.class);
        when(dangerousCustomer.getAccountId()).thenReturn(9L);
        when(dangerousCustomer.getEmail()).thenReturn("user@example.test");
        when(dangerousCustomer.getFullName()).thenReturn("=cmd|' /C calc'!A0");
        when(dangerousCustomer.getBookingCount()).thenReturn(1L);
        when(dangerousCustomer.getTotalSpent()).thenReturn(new BigDecimal("450000"));
        when(dangerousCustomer.getFirstBookingAt()).thenReturn(LocalDateTime.of(2026, 12, 12, 8, 0));
        when(dangerousCustomer.getLatestBookingAt()).thenReturn(LocalDateTime.of(2026, 12, 12, 8, 0));

        when(bookingItemRepository.summarizeRevenueByCategory(any(), any(), any())).thenReturn(List.of());
        when(bookingItemRepository.findTopCustomers(any(), any(), any(), any())).thenReturn(List.of(dangerousCustomer));
        when(bookingItemRepository.summarizeByConsultant(any(), any(), any())).thenReturn(List.of());
        when(categoryRepository.findAllByOrderByIdAsc()).thenReturn(List.of());
        when(consultantRepository.findAllByOrderByIdAsc()).thenReturn(List.of());

        byte[] bytes = reportService.exportCsv("customers", ReportStatusScope.ACTIVE, null, null);
        String text = new String(bytes, StandardCharsets.UTF_8);

        assertTrue(text.startsWith("\uFEFFEmail,Full Name,Total Bookings"));
        assertTrue(text.contains("'=cmd|' /C calc'!A0"));
        assertThrows(
                IllegalArgumentException.class,
                () -> reportService.exportCsv("unknown", ReportStatusScope.ACTIVE, null, null));
    }
}
