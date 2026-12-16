package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.repository.BookingItemRepository;
import poly.asmjav203.repository.BookingItemRepository.PackageBookingCount;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.service.ConsultationCatalogService.HomeCatalogSummary;

class ConsultationCatalogServiceTest {
    private CategoryRepository categoryRepository;
    private ConsultantRepository consultantRepository;
    private PackageRepository packageRepository;
    private BookingItemRepository bookingItemRepository;
    private ConsultationCatalogService catalogService;

    @BeforeEach
    void setUp() {
        categoryRepository = mock(CategoryRepository.class);
        consultantRepository = mock(ConsultantRepository.class);
        packageRepository = mock(PackageRepository.class);
        bookingItemRepository = mock(BookingItemRepository.class);
        catalogService = new ConsultationCatalogService(
                categoryRepository, consultantRepository, packageRepository, bookingItemRepository);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("TC-CAT-001 — Hiển thị danh mục đúng ngôn ngữ và tự dự phòng tiếng Việt nếu thiếu bản tiếng Anh")
    @Tag("smoke")
    void findAllCategories_usesCurrentLocaleWithFallback() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        CategoryEntity entity = new CategoryEntity();
        entity.setId(1);
        entity.setCode("career");
        entity.setActive(true);
        entity.upsertTranslation("vi", "Định hướng nghề nghiệp", "Mô tả VI");
        entity.upsertTranslation("en", "Career direction", "Explore career paths");
        when(categoryRepository.findByActiveTrueOrderByIdAsc()).thenReturn(List.of(entity));

        List<ConsultationCategory> categories = catalogService.findAllCategories();

        assertEquals(1, categories.size());
        assertEquals("Career direction", categories.get(0).getName());
    }

    @Test
    @DisplayName("TC-CAT-002 — Tải dữ liệu gói nổi bật và phổ biến ở Trang chủ chỉ trong đúng 1 lượt truy vấn")
    @Tag("smoke")
    void loadHomeSummary_queriesPackagesOnce() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        PackageEntity low = samplePackage(1, "Gói 1", BigDecimal.valueOf(300000), true);
        PackageEntity high = samplePackage(2, "Gói 2", BigDecimal.valueOf(450000), false);
        when(packageRepository.findByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc())
                .thenReturn(List.of(low, high));
        when(bookingItemRepository.countActiveBookingsByPackage()).thenReturn(List.of(
                bookingCount(1, 2L),
                bookingCount(2, 5L)));

        HomeCatalogSummary summary = catalogService.loadHomeSummary(1);

        assertEquals(2, summary.packageCount());
        assertEquals(1, summary.featuredPackages().size());
        assertEquals(1, summary.featuredPackages().get(0).getId());
        assertEquals(1, summary.popularPackages().size());
        assertEquals(2, summary.popularPackages().get(0).getId());
        assertEquals(5, summary.popularPackages().get(0).getBookingCount());
        verify(packageRepository, times(1))
                .findByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc();
    }

    @Test
    @DisplayName("TC-CAT-003 — Truyền đúng bộ lọc, phân trang và tiêu chí sắp xếp khi tìm kiếm gói tư vấn")
    @Tag("regression")
    void searchPage_delegatesWithPaginationAndSort() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        PackageEntity p1 = samplePackage(1, "Discover strengths", BigDecimal.valueOf(450000), true);
        Page<PackageEntity> entityPage = new PageImpl<>(List.of(p1), PageRequest.of(0, 6), 1);

        when(packageRepository.searchBookable(
                eq("en"), eq(1), eq(BigDecimal.valueOf(400000)), eq(BigDecimal.valueOf(500000)),
                eq("%career%"), any(Pageable.class)))
                .thenReturn(entityPage);
        when(bookingItemRepository.countActiveBookingsByPackage()).thenReturn(List.of(bookingCount(1, 4L)));
        when(bookingItemRepository.countActiveBookingsForBookablePackages()).thenReturn(7L);

        Page<ConsultationPackage> page = catalogService.searchPage(
                "  Career  ", 1, BigDecimal.valueOf(400000), BigDecimal.valueOf(500000), 0, 6, "priceAsc");

        assertEquals(1, page.getTotalElements());
        assertEquals(4, page.getContent().get(0).getBookingCount());
        assertEquals(7, catalogService.getTotalBookingCount());
        assertTrue(catalogService.findPackageById(null).isEmpty());
    }

    private static PackageEntity samplePackage(int id, String name, BigDecimal price, boolean featured) {
        CategoryEntity cat = new CategoryEntity();
        cat.setId(1);
        cat.setCode("career");
        cat.setActive(true);
        cat.upsertTranslation("vi", "Nghề nghiệp", "");
        cat.upsertTranslation("en", "Career", "");

        ConsultantEntity con = new ConsultantEntity();
        con.setId(1);
        con.setFullName("Nguyễn Minh Anh");
        con.setActive(true);
        con.upsertTranslation("vi", "Tư vấn", "Giới thiệu");
        con.upsertTranslation("en", "Career guidance", "Intro");

        PackageEntity pkg = new PackageEntity();
        pkg.setId(id);
        pkg.setCode("pkg-" + id);
        pkg.setCategory(cat);
        pkg.setConsultant(con);
        pkg.setPrice(price);
        pkg.setDurationMinutes(60);
        pkg.setImageUrl("/images/career.svg");
        pkg.setActive(true);
        pkg.setFeatured(featured);
        pkg.upsertTranslation("vi", name, "Mô tả");
        pkg.upsertTranslation("en", name, "Description");
        return pkg;
    }

    private static PackageBookingCount bookingCount(int packageId, long count) {
        return new PackageBookingCount() {
            @Override
            public Integer getPackageId() {
                return packageId;
            }

            @Override
            public long getBookingCount() {
                return count;
            }
        };
    }
}
