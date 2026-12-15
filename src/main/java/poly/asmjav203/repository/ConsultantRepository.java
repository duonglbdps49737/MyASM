package poly.asmjav203.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.ConsultantEntity;

public interface ConsultantRepository extends JpaRepository<ConsultantEntity, Integer> {
    List<ConsultantEntity> findByActiveTrueOrderByIdAsc();

    Optional<ConsultantEntity> findByIdAndActiveTrue(Integer id);

    @EntityGraph(attributePaths = {"account"})
    List<ConsultantEntity> findAllByOrderByIdAsc();

    @EntityGraph(attributePaths = {"account"})
    Optional<ConsultantEntity> findWithAccountById(Integer id);

    @EntityGraph(attributePaths = {"account"})
    Optional<ConsultantEntity> findByAccountEmail(String email);

    @EntityGraph(attributePaths = {"account"})
    List<ConsultantEntity> findByIdInAndAccountIsNotNull(Collection<Integer> ids);

    boolean existsByAccountId(Long accountId);

    boolean existsByAccountIdAndIdNot(Long accountId, Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ConsultantEntity c WHERE c.id = :id")
    Optional<ConsultantEntity> lockById(@Param("id") Integer id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ConsultantEntity c WHERE c.id IN :ids ORDER BY c.id ASC")
    List<ConsultantEntity> lockByIdInOrderByIdAsc(@Param("ids") Collection<Integer> ids);
}
