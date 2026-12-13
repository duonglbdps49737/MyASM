package poly.asmjav203.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.AccountEntity;

public interface AccountRepository extends JpaRepository<AccountEntity, Long> {
    Optional<AccountEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Locks the account row (UPDLOCK/ROWLOCK on SQL Server) to serialize cart and checkout mutations. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AccountEntity a WHERE a.email = :email")
    Optional<AccountEntity> lockByEmail(@Param("email") String email);

    @Query("SELECT DISTINCT a FROM AccountEntity a "
            + "LEFT JOIN FETCH a.roles r "
            + "LEFT JOIN FETCH r.permissions "
            + "WHERE a.email = :email")
    Optional<AccountEntity> findWithRolesAndPermissionsByEmail(@Param("email") String email);

    @Query("SELECT DISTINCT a FROM AccountEntity a LEFT JOIN FETCH a.roles "
            + "WHERE (:pattern IS NULL OR LOWER(a.email) LIKE :pattern ESCAPE '\\' "
            + "OR LOWER(a.fullName) LIKE :pattern ESCAPE '\\') "
            + "ORDER BY a.createdAt DESC, a.id DESC")
    List<AccountEntity> searchWithRoles(@Param("pattern") String pattern);

    @Query("SELECT DISTINCT a FROM AccountEntity a LEFT JOIN FETCH a.roles WHERE a.id = :id")
    Optional<AccountEntity> findWithRolesById(@Param("id") Long id);

    @Query("SELECT COUNT(DISTINCT a.id) FROM AccountEntity a JOIN a.roles r WHERE r.code = :roleCode")
    long countByRoleCode(@Param("roleCode") String roleCode);

    @Query("SELECT DISTINCT a FROM AccountEntity a JOIN a.roles r WHERE r.code = :roleCode")
    List<AccountEntity> findAllByRoleCode(@Param("roleCode") String roleCode);
}
