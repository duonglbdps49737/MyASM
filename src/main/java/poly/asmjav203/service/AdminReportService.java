package poly.asmjav203.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.CategoryTranslationEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.ConsultantTranslationEntity;
import poly.asmjav203.entity.LocalizedTranslation;
import poly.asmjav203.model.AdminReportOverview;
import poly.asmjav203.model.CategoryRevenueReport;
import poly.asmjav203.model.ConsultantPerformanceReport;
import poly.asmjav203.model.ReportStatusScope;
import poly.asmjav203.model.TopCustomerReport;
import poly.asmjav203.repository.BookingItemRepository;
import poly.asmjav203.repository.BookingItemRepository.CategoryRevenueProjection;
import poly.asmjav203.repository.BookingItemRepository.ConsultantReportProjection;
import poly.asmjav203.repository.BookingItemRepository.TopCustomerProjection;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Texts;

/** Aggregates database-backed Admin analytics (REPORT-01) and safe UTF-8 CSV exports. */
@Service
public class AdminReportService {
    public static final int TOP_CUSTOMER_LIMIT = 10;
    private static final String UTF8_BOM = "\uFEFF";
    private static final DateTimeFormatter CSV_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final BookingItemRepository bookingItemRepository;
    private final CategoryRepository categoryRepository;
    private final ConsultantRepository consultantRepository;

    public AdminReportService(
            BookingItemRepository bookingItemRepository,
            CategoryRepository categoryRepository,
            ConsultantRepository consultantRepository) {
        this.bookingItemRepository = bookingItemRepository;
        this.categoryRepository = categoryRepository;
        this.consultantRepository = consultantRepository;
    }

    @Transactional(readOnly = true)
    public AdminReportOverview buildOverview(ReportStatusScope rawScope, LocalDate rawFromDate, LocalDate rawToDate) {
        ReportStatusScope scope = rawScope == null ? ReportStatusScope.ACTIVE : rawScope;
        LocalDate fromDate = rawFromDate;
        LocalDate toDate = rawToDate;
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            LocalDate tmp = fromDate;
            fromDate = toDate;
            toDate = tmp;
        }
        LocalDateTime fromAt = fromDate == null ? null : fromDate.atStartOfDay();
        LocalDateTime toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay();
        String language = Languages.current();

        List<CategoryRevenueProjection> categoryRows =
                bookingItemRepository.summarizeRevenueByCategory(scope.getStatusCodes(), fromAt, toExclusive);
        List<TopCustomerProjection> customerRows = bookingItemRepository.findTopCustomers(
                scope.getStatusCodes(), fromAt, toExclusive, PageRequest.of(0, TOP_CUSTOMER_LIMIT));
        List<ConsultantReportProjection> consultantRows =
                bookingItemRepository.summarizeByConsultant(scope.getStatusCodes(), fromAt, toExclusive);

        Map<Integer, String> categoryNames = loadLocalizedCategoryNames(language);
        Map<Integer, String> consultantSpecialties = loadLocalizedConsultantSpecialties(language);

        BigDecimal totalRevenue = categoryRows.stream()
                .map(row -> nonNullAmount(row.getTotalRevenue()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long totalSessions = categoryRows.stream()
                .mapToLong(CategoryRevenueProjection::getBookingCount)
                .sum();

        List<CategoryRevenueReport> categories = categoryRows.stream()
                .map(row -> {
                    BigDecimal revenue = nonNullAmount(row.getTotalRevenue());
                    return new CategoryRevenueReport(
                            row.getCategoryId(),
                            row.getCategoryCode(),
                            categoryNames.getOrDefault(row.getCategoryId(), row.getCategoryCode()),
                            row.getBookingCount(),
                            revenue,
                            nonNullAmount(row.getMaxPrice()),
                            nonNullAmount(row.getMinPrice()),
                            toRoundedAmount(row.getAvgPrice()),
                            sharePercent(revenue, totalRevenue));
                })
                .toList();

        List<TopCustomerReport> customers = customerRows.stream()
                .map(row -> new TopCustomerReport(
                        row.getAccountId(),
                        row.getEmail(),
                        row.getFullName(),
                        row.getBookingCount(),
                        nonNullAmount(row.getTotalSpent()),
                        row.getFirstBookingAt(),
                        row.getLatestBookingAt()))
                .toList();

        long consultantSessionTotal = consultantRows.stream()
                .mapToLong(ConsultantReportProjection::getSessionCount)
                .sum();
        List<ConsultantPerformanceReport> consultants = consultantRows.stream()
                .map(row -> new ConsultantPerformanceReport(
                        row.getConsultantId(),
                        row.getConsultantCode(),
                        row.getFullName(),
                        consultantSpecialties.getOrDefault(row.getConsultantId(), ""),
                        row.getSessionCount(),
                        nonNullAmount(row.getTotalRevenue()),
                        sharePercent(row.getSessionCount(), consultantSessionTotal)))
                .toList();

        return new AdminReportOverview(
                scope,
                fromDate,
                toDate,
                totalRevenue,
                totalSessions,
                categories.size(),
                consultants.size(),
                categories,
                customers,
                consultants);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(String section, ReportStatusScope scope, LocalDate fromDate, LocalDate toDate) {
        String normalizedSection = Texts.lower(section);
        AdminReportOverview overview = buildOverview(scope, fromDate, toDate);
        StringBuilder csv = new StringBuilder(UTF8_BOM);

        switch (normalizedSection) {
            case "category" -> {
                appendCsvRow(csv, "Category Code", "Category Name", "Bookings", "Total Revenue (VND)", "Max Price", "Min Price", "Average Price");
                for (CategoryRevenueReport row : overview.getRevenueByCategory()) {
                    appendCsvRow(
                            csv,
                            row.getCategoryCode(),
                            row.getCategoryName(),
                            String.valueOf(row.getBookingCount()),
                            row.getTotalRevenue().toPlainString(),
                            row.getMaxPrice().toPlainString(),
                            row.getMinPrice().toPlainString(),
                            row.getAveragePrice().toPlainString());
                }
            }
            case "customers" -> {
                appendCsvRow(csv, "Email", "Full Name", "Total Bookings", "Total Spent (VND)", "First Booking", "Latest Booking");
                for (TopCustomerReport row : overview.getTopCustomers()) {
                    appendCsvRow(
                            csv,
                            row.getEmail(),
                            row.getFullName(),
                            String.valueOf(row.getBookingCount()),
                            row.getTotalSpent().toPlainString(),
                            formatDateTime(row.getFirstBookingAt()),
                            formatDateTime(row.getLatestBookingAt()));
                }
            }
            case "consultants" -> {
                appendCsvRow(csv, "Consultant Code", "Full Name", "Specialty", "Sessions", "Total Revenue (VND)");
                for (ConsultantPerformanceReport row : overview.getConsultantPerformance()) {
                    appendCsvRow(
                            csv,
                            row.getConsultantCode(),
                            row.getFullName(),
                            row.getSpecialty(),
                            String.valueOf(row.getSessionCount()),
                            row.getTotalRevenue().toPlainString());
                }
            }
            default -> throw new IllegalArgumentException("Unsupported report export section: " + section);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private Map<Integer, String> loadLocalizedCategoryNames(String language) {
        Map<Integer, String> names = new LinkedHashMap<>();
        for (CategoryEntity entity : categoryRepository.findAllByOrderByIdAsc()) {
            String name = LocalizedTranslation.findWithFallback(entity.getTranslations(), language)
                    .map(CategoryTranslationEntity::getName)
                    .orElse(entity.getCode());
            names.put(entity.getId(), name);
        }
        return names;
    }

    private Map<Integer, String> loadLocalizedConsultantSpecialties(String language) {
        Map<Integer, String> specialties = new LinkedHashMap<>();
        for (ConsultantEntity entity : consultantRepository.findAllByOrderByIdAsc()) {
            String specialty = LocalizedTranslation.findWithFallback(entity.getTranslations(), language)
                    .map(ConsultantTranslationEntity::getSpecialty)
                    .orElse("");
            specialties.put(entity.getId(), specialty);
        }
        return specialties;
    }

    private static BigDecimal nonNullAmount(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal toRoundedAmount(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(value).setScale(0, RoundingMode.HALF_UP);
    }

    private static int sharePercent(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() <= 0 || part == null || part.signum() <= 0) {
            return 0;
        }
        return Math.min(100, part.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue());
    }

    private static int sharePercent(long part, long total) {
        if (total <= 0 || part <= 0) {
            return 0;
        }
        return (int) Math.min(100L, Math.round((part * 100.0) / total));
    }

    private static String formatDateTime(LocalDateTime dateTime) {
        return dateTime == null ? "" : CSV_DATE_TIME.format(dateTime);
    }

    private static void appendCsvRow(StringBuilder out, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(escapeCsvCell(cells[i]));
        }
        out.append("\r\n");
    }

    /** RFC-4180 CSV escaping with spreadsheet formula-injection neutralization. */
    static String escapeCsvCell(String raw) {
        String value = raw == null ? "" : raw;
        if (!value.isEmpty()) {
            char first = value.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                value = "'" + value;
            }
        }
        boolean needsQuotes = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
