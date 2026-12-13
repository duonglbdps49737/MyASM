package poly.asmjav203.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import poly.asmjav203.entity.BookingItemEntity;

public interface BookingItemRepository extends JpaRepository<BookingItemEntity, Long> {
    List<BookingItemEntity> findByBookingIdOrderByIdAsc(Long bookingId);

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

    interface PackageBookingCount {
        Integer getPackageId();

        long getBookingCount();
    }
}
