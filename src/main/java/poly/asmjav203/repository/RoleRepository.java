package poly.asmjav203.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import poly.asmjav203.entity.RoleEntity;

public interface RoleRepository extends JpaRepository<RoleEntity, Integer> {
    Optional<RoleEntity> findByCode(String code);

    List<RoleEntity> findAllByOrderByCodeAsc();

    List<RoleEntity> findByCodeIn(Collection<String> codes);
}
