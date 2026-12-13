package poly.asmjav203.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.repository.BookingItemRepository;
import poly.asmjav203.repository.BookingItemRepository.PackageBookingCount;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Texts;

/** Public (student-facing) catalog backed by Spring Data JPA with Sort and Pageable support. */
@Service
@Transactional(readOnly = true)
public class ConsultationCatalogService {
    public static final int DEFAULT_PAGE_SIZE = 6;

    private static final Comparator<ConsultationPackage> MOST_BOOKED_FIRST =
            Comparator.comparing(ConsultationPackage::getBookingCount, Comparator.reverseOrder())
                    .thenComparing(ConsultationPackage::getId);

    private final CategoryRepository categoryRepository;
    private final ConsultantRepository consultantRepository;
    private final PackageRepository packageRepository;
    private final BookingItemRepository bookingItemRepository;

    public ConsultationCatalogService(
            CategoryRepository categoryRepository,
            ConsultantRepository consultantRepository,
            PackageRepository packageRepository,
            BookingItemRepository bookingItemRepository) {
        this.categoryRepository = categoryRepository;
        this.consultantRepository = consultantRepository;
        this.packageRepository = packageRepository;
        this.bookingItemRepository = bookingItemRepository;
    }

    public List<ConsultationCategory> findAllCategories() {
        String language = Languages.current();
        return categoryRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(entity -> CatalogMapper.toCategory(entity, language))
                .toList();
    }

    public List<Consultant> findAllConsultants() {
        String language = Languages.current();
        return consultantRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(entity -> CatalogMapper.toConsultant(entity, language))
                .toList();
    }

    public List<ConsultationPackage> findAllActivePackages() {
        return mapPackages(packageRepository.findByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc());
    }

    public Optional<ConsultationPackage> findPackageById(Integer id) {
        if (id == null) {
            return Optional.empty();
        }
        String language = Languages.current();
        Map<Integer, Integer> counts = bookingCountsByPackage();
        return packageRepository.findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(id)
                .map(entity -> CatalogMapper.toPackage(entity, language, counts));
    }

    public Optional<Consultant> findConsultantById(Integer id) {
        if (id == null) {
            return Optional.empty();
        }
        String language = Languages.current();
        return consultantRepository.findByIdAndActiveTrue(id)
                .map(entity -> CatalogMapper.toConsultant(entity, language));
    }

    public List<ConsultationPackage> findFeaturedPackages() {
        return mapPackages(
                packageRepository.findByFeaturedTrueAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc());
    }

    public List<ConsultationPackage> findPopularPackages(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return mapPackages(packageRepository.findPopularBookable(PageRequest.of(0, limit)));
    }

    public List<ConsultationPackage> findRelatedPackages(ConsultationPackage selected, int limit) {
        if (selected == null || limit <= 0) {
            return List.of();
        }
        return mapPackages(packageRepository.findRelatedBookable(
                selected.getId(), selected.getCategory().getId(), PageRequest.of(0, limit)));
    }

    public List<ConsultationPackage> search(
            String keyword,
            Integer categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice) {
        return searchPage(keyword, categoryId, minPrice, maxPrice, 0, Integer.MAX_VALUE, "default").getContent();
    }

    /**
     * Paginated and sortable catalog search using Spring Data {@link Pageable} and {@link Sort}.
     * Supported {@code sortBy} values: {@code default}, {@code priceAsc}, {@code priceDesc},
     * {@code newest}, {@code popular}.
     */
    public Page<ConsultationPackage> searchPage(
            String keyword,
            Integer categoryId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            int page,
            int size,
            String sortBy) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? DEFAULT_PAGE_SIZE : size;
        String language = Languages.current();
        String lower = Texts.lower(keyword);
        String pattern = lower.isEmpty() ? null : Texts.containsPattern(lower);
        Map<Integer, Integer> counts = bookingCountsByPackage();

        if ("popular".equalsIgnoreCase(sortBy)) {
            List<ConsultationPackage> allMatches = packageRepository
                    .searchBookable(language, categoryId, minPrice, maxPrice, pattern, Pageable.unpaged())
                    .stream()
                    .map(entity -> CatalogMapper.toPackage(entity, language, counts))
                    .sorted(MOST_BOOKED_FIRST)
                    .toList();
            return slicePage(allMatches, PageRequest.of(safePage, safeSize));
        }

        Pageable pageable = safeSize == Integer.MAX_VALUE
                ? Pageable.unpaged(resolveSort(sortBy))
                : PageRequest.of(safePage, safeSize, resolveSort(sortBy));
        Page<PackageEntity> entityPage = packageRepository.searchBookable(
                language, categoryId, minPrice, maxPrice, pattern, pageable);
        return entityPage.map(entity -> CatalogMapper.toPackage(entity, language, counts));
    }

    public int getTotalBookingCount() {
        return (int) bookingItemRepository.countActiveBookingsForBookablePackages();
    }

    /** Loads featured packages, top popular packages and active package count in a single package query. */
    public HomeCatalogSummary loadHomeSummary(int popularLimit) {
        List<ConsultationPackage> active = findAllActivePackages();
        List<ConsultationPackage> featured = active.stream()
                .filter(ConsultationPackage::isFeatured)
                .toList();
        List<ConsultationPackage> popular = popularLimit <= 0
                ? List.of()
                : active.stream().sorted(MOST_BOOKED_FIRST).limit(popularLimit).toList();
        return new HomeCatalogSummary(featured, popular, active.size());
    }

    private List<ConsultationPackage> mapPackages(List<PackageEntity> entities) {
        if (entities.isEmpty()) {
            return List.of();
        }
        String language = Languages.current();
        Map<Integer, Integer> counts = bookingCountsByPackage();
        return entities.stream()
                .map(entity -> CatalogMapper.toPackage(entity, language, counts))
                .toList();
    }

    private Map<Integer, Integer> bookingCountsByPackage() {
        Map<Integer, Integer> counts = new HashMap<>();
        for (PackageBookingCount row : bookingItemRepository.countActiveBookingsByPackage()) {
            counts.put(row.getPackageId(), (int) row.getBookingCount());
        }
        return counts;
    }

    static Sort resolveSort(String sortBy) {
        if (sortBy == null) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        return switch (sortBy) {
            case "priceAsc" -> Sort.by(Sort.Direction.ASC, "price").and(Sort.by(Sort.Direction.ASC, "id"));
            case "priceDesc" -> Sort.by(Sort.Direction.DESC, "price").and(Sort.by(Sort.Direction.ASC, "id"));
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
    }

    private static <T> Page<T> slicePage(List<T> items, Pageable pageable) {
        int start = (int) Math.min(pageable.getOffset(), items.size());
        int end = Math.min(start + pageable.getPageSize(), items.size());
        return new PageImpl<>(items.subList(start, end), pageable, items.size());
    }

    public record HomeCatalogSummary(
            List<ConsultationPackage> featuredPackages,
            List<ConsultationPackage> popularPackages,
            int packageCount) {
    }
}
