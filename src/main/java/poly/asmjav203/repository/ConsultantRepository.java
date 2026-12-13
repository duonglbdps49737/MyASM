package poly.asmjav203.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
