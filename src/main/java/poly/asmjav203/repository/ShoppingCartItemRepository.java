package poly.asmjav203.repository;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import poly.asmjav203.entity.ShoppingCartItemEntity;

public interface ShoppingCartItemRepository extends JpaRepository<ShoppingCartItemEntity, Long> {
    @EntityGraph(attributePaths = {
        "consultationPackage",
        "consultationPackage.category",
        "consultationPackage.consultant"
    })
    List<ShoppingCartItemEntity> findByCartIdOrderByAddedAtAscIdAsc(Long cartId);

    boolean existsByCartIdAndConsultationPackageId(Long cartId, Integer packageId);

    long deleteByIdAndCartId(Long id, Long cartId);
}
