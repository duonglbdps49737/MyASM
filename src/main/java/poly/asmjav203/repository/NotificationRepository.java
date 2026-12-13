package poly.asmjav203.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.NotificationEntity;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {
    List<NotificationEntity> findByAccountEmailOrderByCreatedAtDescIdDesc(String email, Pageable pageable);

    long countByAccountEmailAndReadFalse(String email);

    Optional<NotificationEntity> findByIdAndAccountEmail(Long id, String email);

    @Modifying
    @Query("UPDATE NotificationEntity n SET n.read = true WHERE n.id = :id AND n.read = false")
    int markRead(@Param("id") Long id);

    @Modifying
    @Query("UPDATE NotificationEntity n SET n.read = true "
            + "WHERE n.account.id IN (SELECT a.id FROM AccountEntity a WHERE a.email = :email) "
            + "AND n.read = false")
    int markAllReadByEmail(@Param("email") String email);
}
