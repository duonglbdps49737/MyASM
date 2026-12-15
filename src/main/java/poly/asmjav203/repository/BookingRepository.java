package poly.asmjav203.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.BookingEntity;

public interface BookingRepository extends JpaRepository<BookingEntity, Long> {
    @EntityGraph(attributePaths = {"items", "items.consultant", "items.consultant.account"})
    List<BookingEntity> findAllByOrderByCreatedAtDescIdDesc();

    @EntityGraph(attributePaths = {"items", "items.consultant", "items.consultant.account"})
    List<BookingEntity> findByStatusOrderByCreatedAtDescIdDesc(String status);

    @EntityGraph(attributePaths = {"items"})
    List<BookingEntity> findByAccountEmailOrderByCreatedAtDescIdDesc(String email);

    @EntityGraph(attributePaths = {"items", "items.consultant", "items.consultant.account"})
    Optional<BookingEntity> findWithItemsById(Long id);

    @EntityGraph(attributePaths = {"items"})
    @Query("SELECT b FROM BookingEntity b "
            + "WHERE EXISTS (SELECT 1 FROM BookingItemEntity bi "
            + "WHERE bi.booking = b AND bi.consultant.id = :consultantId "
            + "AND (:date IS NULL OR bi.preferredDate = :date)) "
            + "AND (:status IS NULL OR b.status = :status) "
            + "ORDER BY b.createdAt DESC, b.id DESC")
    List<BookingEntity> findByConsultantSchedule(
            @Param("consultantId") Integer consultantId,
            @Param("status") String status,
            @Param("date") LocalDate date);

    @EntityGraph(attributePaths = {"items", "items.consultant"})
    @Query("SELECT b FROM BookingEntity b "
            + "WHERE b.id = :bookingId "
            + "AND EXISTS (SELECT 1 FROM BookingItemEntity bi "
            + "WHERE bi.booking = b AND bi.consultant.id = :consultantId)")
    Optional<BookingEntity> findWithItemsByIdAndConsultantId(
            @Param("bookingId") Long bookingId,
            @Param("consultantId") Integer consultantId);

    @Query("SELECT COUNT(b.id) FROM BookingEntity b "
            + "WHERE b.status = 'PENDING' "
            + "AND EXISTS (SELECT 1 FROM BookingItemEntity bi "
            + "WHERE bi.booking = b AND bi.consultant.id = :consultantId)")
    long countPendingByConsultantId(@Param("consultantId") Integer consultantId);

    @Query("SELECT CASE WHEN COUNT(bi.id) > 0 THEN true ELSE false END "
            + "FROM BookingItemEntity bi "
            + "WHERE bi.booking.id = :bookingId AND bi.consultant.id = :consultantId")
    boolean existsByIdAndConsultantId(
            @Param("bookingId") Long bookingId,
            @Param("consultantId") Integer consultantId);

    @Query("SELECT b.account.id AS accountId, COUNT(bi.id) AS itemCount "
            + "FROM BookingEntity b LEFT JOIN b.items bi "
            + "WHERE b.id = :bookingId GROUP BY b.account.id")
    Optional<BookingOwnerProjection> findOwnerProjection(@Param("bookingId") Long bookingId);

    long countByStatus(String status);

    /** Atomic conditional transition from PENDING so concurrent decisions cannot overwrite each other. */
    @Modifying
    @Query("UPDATE BookingEntity b SET b.status = :targetStatus, b.updatedAt = :now "
            + "WHERE b.id = :bookingId AND b.status = 'PENDING'")
    int transitionFromPending(
            @Param("bookingId") Long bookingId,
            @Param("targetStatus") String targetStatus,
            @Param("now") LocalDateTime now);

    interface BookingOwnerProjection {
        Long getAccountId();

        int getItemCount();
    }
}
