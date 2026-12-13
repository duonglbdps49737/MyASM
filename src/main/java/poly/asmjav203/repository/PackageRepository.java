package poly.asmjav203.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import poly.asmjav203.entity.PackageEntity;

public interface PackageRepository extends JpaRepository<PackageEntity, Integer> {
    // ---------------------------------------------------------------- Derived Query Methods (DSL)

    @EntityGraph(attributePaths = {"category", "consultant"})
    List<PackageEntity> findAllByOrderByIdAsc();

    @EntityGraph(attributePaths = {"category", "consultant"})
    List<PackageEntity> findByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc();

    @EntityGraph(attributePaths = {"category", "consultant"})
    Optional<PackageEntity> findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(Integer id);

    @EntityGraph(attributePaths = {"category", "consultant"})
    List<PackageEntity> findByCategoryIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc(
            Integer categoryId);

    @EntityGraph(attributePaths = {"category", "consultant"})
    List<PackageEntity> findByPriceBetweenAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc(
            BigDecimal minPrice, BigDecimal maxPrice);

    @EntityGraph(attributePaths = {"category", "consultant"})
    List<PackageEntity> findByFeaturedTrueAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc();

    boolean existsByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(Integer id);

    long countByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue();

    // ---------------------------------------------------------------- @Query JPQL + Pagination

    @EntityGraph(attributePaths = {"category", "consultant"})
    @Query("SELECT p FROM PackageEntity p "
            + "WHERE p.active = true AND p.category.active = true AND p.consultant.active = true "
            + "AND p.category.id = :categoryId AND p.id <> :excludeId "
            + "ORDER BY p.id ASC")
    List<PackageEntity> findRelatedBookable(
            @Param("excludeId") Integer excludeId,
            @Param("categoryId") Integer categoryId,
            Pageable pageable);

    @EntityGraph(attributePaths = {"category", "consultant"})
    @Query("SELECT p FROM PackageEntity p "
            + "WHERE p.active = true AND p.category.active = true AND p.consultant.active = true "
            + "AND (:categoryId IS NULL OR p.category.id = :categoryId) "
            + "AND (:minPrice IS NULL OR p.price >= :minPrice) "
            + "AND (:maxPrice IS NULL OR p.price <= :maxPrice) "
            + "AND (:pattern IS NULL "
            + "OR LOWER(p.code) LIKE :pattern ESCAPE '\\' "
            + "OR LOWER(p.consultant.fullName) LIKE :pattern ESCAPE '\\' "
            + "OR EXISTS (SELECT 1 FROM PackageTranslationEntity pt "
            + "   WHERE pt.consultationPackage = p AND pt.id.locale IN (:language, 'vi') "
            + "   AND (LOWER(pt.name) LIKE :pattern ESCAPE '\\' OR LOWER(pt.description) LIKE :pattern ESCAPE '\\')) "
            + "OR EXISTS (SELECT 1 FROM CategoryTranslationEntity ct "
            + "   WHERE ct.category = p.category AND ct.id.locale IN (:language, 'vi') "
            + "   AND LOWER(ct.name) LIKE :pattern ESCAPE '\\') "
            + "OR EXISTS (SELECT 1 FROM ConsultantTranslationEntity nt "
            + "   WHERE nt.consultant = p.consultant AND nt.id.locale IN (:language, 'vi') "
            + "   AND (LOWER(nt.specialty) LIKE :pattern ESCAPE '\\' "
            + "        OR LOWER(nt.introduction) LIKE :pattern ESCAPE '\\')))")
    Page<PackageEntity> searchBookable(
            @Param("language") String language,
            @Param("categoryId") Integer categoryId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("pattern") String pattern,
            Pageable pageable);

    @EntityGraph(attributePaths = {"category", "consultant"})
    @Query("SELECT p FROM PackageEntity p "
            + "WHERE p.active = true AND p.category.active = true AND p.consultant.active = true "
            + "ORDER BY (SELECT COUNT(bi.id) FROM BookingItemEntity bi "
            + "   WHERE bi.consultationPackage = p AND bi.booking.status IN ('PENDING', 'CONFIRMED')) DESC, p.id ASC")
    List<PackageEntity> findPopularBookable(Pageable pageable);
}
