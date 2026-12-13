package poly.asmjav203.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import poly.asmjav203.entity.CategoryEntity;

public interface CategoryRepository extends JpaRepository<CategoryEntity, Integer> {
    List<CategoryEntity> findByActiveTrueOrderByIdAsc();

    List<CategoryEntity> findAllByOrderByIdAsc();
}
