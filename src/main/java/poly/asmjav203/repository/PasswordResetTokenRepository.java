package poly.asmjav203.repository;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.PasswordResetTokenEntity;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetTokenEntity, Long> {
    @EntityGraph(attributePaths = {"account"})
    Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash);

    @Modifying
    @Query("DELETE FROM PasswordResetTokenEntity t WHERE t.account.id = :accountId AND t.usedAt IS NULL")
    int deleteUnusedByAccountId(@Param("accountId") Long accountId);

    @Modifying
    @Query("DELETE FROM PasswordResetTokenEntity t WHERE t.expiresAt < :cutoff OR t.usedAt IS NOT NULL")
    int purgeExpiredOrUsed(@Param("cutoff") LocalDateTime cutoff);
}
