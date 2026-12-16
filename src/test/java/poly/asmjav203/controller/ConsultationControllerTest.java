package poly.asmjav203.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.service.ConsultationCatalogService;

@WebMvcTest(ConsultationController.class)
@Import(SecurityConfig.class)
class ConsultationControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsultationCatalogService catalogService;

    @Test
    @DisplayName("TC-CAT-003 — Danh sách gói tư vấn hỗ trợ phân trang (6 gói/trang) và sắp xếp theo giá")
    @Tag("smoke")
    void list_withPaginationAndSort_rendersPage() throws Exception {
        ConsultationCategory category = new ConsultationCategory(1, "Định hướng nghề nghiệp", "Mô tả");
        Consultant consultant = new Consultant(1, "Nguyễn Minh Anh", "Tư vấn nghề nghiệp", "Giới thiệu");
        ConsultationPackage pkg = new ConsultationPackage(
                1, "Khám phá thế mạnh", "/images/career.svg", category, consultant,
                new BigDecimal("450000"), 60, true, "Mô tả gói", true, 12);

        when(catalogService.searchPage(
                "career", 1, new BigDecimal("300000"), new BigDecimal("500000"),
                1, ConsultationCatalogService.DEFAULT_PAGE_SIZE, "priceAsc"))
                .thenReturn(new PageImpl<>(List.of(pkg), PageRequest.of(1, 6), 7));
        when(catalogService.findAllCategories()).thenReturn(List.of(category));

        mockMvc.perform(get("/consultation/list")
                        .param("keyword", "career")
                        .param("categoryId", "1")
                        .param("min", "300000")
                        .param("max", "500000")
                        .param("page", "1")
                        .param("sort", "priceAsc"))
                .andExpect(status().isOk())
                .andExpect(view().name("consultation/list"))
                .andExpect(model().attribute("totalElements", 7L))
                .andExpect(model().attribute("sort", "priceAsc"))
                .andExpect(model().attributeExists("packagePage", "packages", "categories"));
    }

    @Test
    @DisplayName("TC-CAT-004 — Xem đầy đủ trang chi tiết gói tư vấn đang mở bán")
    @Tag("smoke")
    void detail_existingPackage_rendersDetailView() throws Exception {
        ConsultationCategory category = new ConsultationCategory(1, "Định hướng nghề nghiệp", "Mô tả chủ đề");
        Consultant consultant = new Consultant(1, "Nguyễn Minh Anh", "Tư vấn nghề nghiệp", "Giới thiệu chuyên viên");
        ConsultationPackage pkg = new ConsultationPackage(
                1,
                "Khám phá thế mạnh",
                "/images/career.svg",
                category,
                consultant,
                new BigDecimal("450000"),
                60,
                true,
                "Mô tả gói",
                true,
                12);

        when(catalogService.findPackageById(1)).thenReturn(Optional.of(pkg));
        when(catalogService.findRelatedPackages(pkg, 3)).thenReturn(List.of());

        mockMvc.perform(get("/consultation/detail/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("consultation/detail"))
                .andExpect(model().attribute("consultationPackage", pkg))
                .andExpect(model().attributeExists("relatedPackages"));
    }

    @Test
    @DisplayName("TC-CAT-005 — Trả lỗi Không tìm thấy (404) khi mở gói tư vấn không tồn tại")
    @Tag("regression")
    void detail_missingPackage_returns404() throws Exception {
        when(catalogService.findPackageById(999)).thenReturn(Optional.empty());

        mockMvc.perform(get("/consultation/detail/999"))
                .andExpect(status().isNotFound());
    }
}
