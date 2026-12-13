package poly.asmjav203.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.ShoppingCartEntity;

public interface ShoppingCartRepository extends JpaRepository<ShoppingCartEntity, Long> {
    Optional<ShoppingCartEntity> findFirstByAccountEmailAndStatusOrderByUpdatedAtDescIdDesc(
            String email, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ShoppingCartEntity c "
            + "WHERE c.account.id = :accountId AND c.status = 'ACTIVE' "
            + "ORDER BY c.updatedAt DESC, c.id DESC")
    List<ShoppingCartEntity> lockActiveByAccountId(@Param("accountId") Long accountId, Pageable pageable);

    @Modifying
    @Query("UPDATE ShoppingCartEntity c SET c.status = 'CONVERTED', c.updatedAt = :now "
            + "WHERE c.id = :cartId AND c.account.id = :accountId AND c.status = 'ACTIVE'")
    int markConverted(
            @Param("cartId") Long cartId,
            @Param("accountId") Long accountId,
            @Param("now") LocalDateTime now);
}
