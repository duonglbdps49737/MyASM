package poly.asmjav203.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.BookingItemEntity;

public interface BookingItemRepository extends JpaRepository<BookingItemEntity, Long> {
    List<BookingItemEntity> findByBookingIdOrderByIdAsc(Long bookingId);

    @Query("SELECT CASE WHEN COUNT(bi.id) > 0 THEN true ELSE false END "
            + "FROM BookingItemEntity bi "
            + "WHERE bi.consultant.id = :consultantId "
            + "AND bi.preferredDate = :preferredDate "
            + "AND bi.preferredTime = :preferredTime "
            + "AND bi.booking.status IN :statuses")
    boolean existsOccupiedSlot(
            @Param("consultantId") Integer consultantId,
            @Param("preferredDate") LocalDate preferredDate,
            @Param("preferredTime") String preferredTime,
            @Param("statuses") Collection<String> statuses);

    @Query("SELECT CASE WHEN COUNT(bi.id) > 0 THEN true ELSE false END "
            + "FROM BookingItemEntity bi "
            + "WHERE bi.consultant.id = :consultantId "
            + "AND bi.preferredDate = :preferredDate "
            + "AND bi.preferredTime = :preferredTime "
            + "AND bi.booking.status IN :statuses "
            + "AND bi.booking.id <> :excludedBookingId")
    boolean existsOccupiedSlotExcludingBooking(
            @Param("consultantId") Integer consultantId,
            @Param("preferredDate") LocalDate preferredDate,
            @Param("preferredTime") String preferredTime,
            @Param("statuses") Collection<String> statuses,
            @Param("excludedBookingId") Long excludedBookingId);

    @Query("SELECT DISTINCT bi.preferredTime "
            + "FROM BookingItemEntity bi "
            + "WHERE bi.consultant.id = :consultantId "
            + "AND bi.preferredDate = :preferredDate "
            + "AND bi.booking.status IN :statuses")
    List<String> findOccupiedTimes(
            @Param("consultantId") Integer consultantId,
            @Param("preferredDate") LocalDate preferredDate,
            @Param("statuses") Collection<String> statuses);

    /** Active (PENDING/CONFIRMED) booking count grouped by package using a Spring Data Projection. */
    @Query("SELECT bi.consultationPackage.id AS packageId, COUNT(bi.id) AS bookingCount "
            + "FROM BookingItemEntity bi "
            + "WHERE bi.consultationPackage IS NOT NULL "
            + "AND bi.booking.status IN ('PENDING', 'CONFIRMED') "
            + "GROUP BY bi.consultationPackage.id")
    List<PackageBookingCount> countActiveBookingsByPackage();

    @Query("SELECT COUNT(bi.id) FROM BookingItemEntity bi "
            + "WHERE bi.consultationPackage IS NOT NULL "
            + "AND bi.consultationPackage.active = true "
            + "AND bi.consultationPackage.category.active = true "
            + "AND bi.consultationPackage.consultant.active = true "
            + "AND bi.booking.status IN ('PENDING', 'CONFIRMED')")
    long countActiveBookingsForBookablePackages();

    @Query("SELECT c.id AS categoryId, c.code AS categoryCode, "
            + "COUNT(bi.id) AS bookingCount, "
            + "SUM(bi.priceSnapshot) AS totalRevenue, "
            + "MAX(bi.priceSnapshot) AS maxPrice, "
            + "MIN(bi.priceSnapshot) AS minPrice, "
            + "AVG(bi.priceSnapshot) AS avgPrice "
            + "FROM BookingItemEntity bi "
            + "JOIN bi.booking b "
            + "JOIN bi.consultationPackage p "
            + "JOIN p.category c "
            + "WHERE b.status IN :statuses "
            + "AND (:fromAt IS NULL OR b.createdAt >= :fromAt) "
            + "AND (:toExclusive IS NULL OR b.createdAt < :toExclusive) "
            + "GROUP BY c.id, c.code "
            + "ORDER BY SUM(bi.priceSnapshot) DESC, COUNT(bi.id) DESC")
    List<CategoryRevenueProjection> summarizeRevenueByCategory(
            @Param("statuses") Collection<String> statuses,
            @Param("fromAt") LocalDateTime fromAt,
            @Param("toExclusive") LocalDateTime toExclusive);

    @Query("SELECT a.id AS accountId, a.email AS email, a.fullName AS fullName, "
            + "COUNT(DISTINCT b.id) AS bookingCount, "
            + "SUM(bi.priceSnapshot) AS totalSpent, "
            + "MIN(b.createdAt) AS firstBookingAt, "
            + "MAX(b.createdAt) AS latestBookingAt "
            + "FROM BookingItemEntity bi "
            + "JOIN bi.booking b "
            + "JOIN b.account a "
            + "WHERE b.status IN :statuses "
            + "AND (:fromAt IS NULL OR b.createdAt >= :fromAt) "
            + "AND (:toExclusive IS NULL OR b.createdAt < :toExclusive) "
            + "GROUP BY a.id, a.email, a.fullName "
            + "ORDER BY COUNT(DISTINCT b.id) DESC, SUM(bi.priceSnapshot) DESC, MAX(b.createdAt) DESC")
    List<TopCustomerProjection> findTopCustomers(
            @Param("statuses") Collection<String> statuses,
            @Param("fromAt") LocalDateTime fromAt,
            @Param("toExclusive") LocalDateTime toExclusive,
            Pageable pageable);

    @Query("SELECT con.id AS consultantId, con.code AS consultantCode, con.fullName AS fullName, "
            + "COUNT(bi.id) AS sessionCount, "
            + "SUM(bi.priceSnapshot) AS totalRevenue "
            + "FROM BookingItemEntity bi "
            + "JOIN bi.booking b "
            + "JOIN bi.consultant con "
            + "WHERE b.status IN :statuses "
            + "AND (:fromAt IS NULL OR b.createdAt >= :fromAt) "
            + "AND (:toExclusive IS NULL OR b.createdAt < :toExclusive) "
            + "GROUP BY con.id, con.code, con.fullName "
            + "ORDER BY COUNT(bi.id) DESC, SUM(bi.priceSnapshot) DESC")
    List<ConsultantReportProjection> summarizeByConsultant(
            @Param("statuses") Collection<String> statuses,
            @Param("fromAt") LocalDateTime fromAt,
            @Param("toExclusive") LocalDateTime toExclusive);

    interface PackageBookingCount {
        Integer getPackageId();

        long getBookingCount();
    }

    interface CategoryRevenueProjection {
        Integer getCategoryId();

        String getCategoryCode();

        long getBookingCount();

        BigDecimal getTotalRevenue();

        BigDecimal getMaxPrice();

        BigDecimal getMinPrice();

        Double getAvgPrice();
    }

    interface TopCustomerProjection {
        Long getAccountId();

        String getEmail();

        String getFullName();

        long getBookingCount();

        BigDecimal getTotalSpent();

        LocalDateTime getFirstBookingAt();

        LocalDateTime getLatestBookingAt();
    }

    interface ConsultantReportProjection {
        Integer getConsultantId();

        String getConsultantCode();

        String getFullName();

        long getSessionCount();

        BigDecimal getTotalRevenue();
    }
}
