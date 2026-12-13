package poly.asmjav203.repository;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import poly.asmjav203.entity.BookingStatusHistoryEntity;

public interface BookingStatusHistoryRepository extends JpaRepository<BookingStatusHistoryEntity, Long> {
    @EntityGraph(attributePaths = {"changedBy"})
    List<BookingStatusHistoryEntity> findByBookingIdOrderByChangedAtDescIdDesc(Long bookingId);
}
