package poly.asmjav203.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.AdminCategoryForm;
import poly.asmjav203.service.AdminCatalogService;
import poly.asmjav203.service.AdminCatalogService.ConsultantAccountAlreadyLinkedException;
import poly.asmjav203.service.ImageStorageService;
import poly.asmjav203.service.ImageStorageService.InvalidImageException;

@WebMvcTest(AdminCatalogController.class)
@Import(SecurityConfig.class)
class AdminCatalogControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminCatalogService adminCatalogService;

    @MockitoBean
    private ImageStorageService imageStorageService;

    @Test
    @DisplayName("TC-ADM-007 — Chặn Sinh viên truy cập khu vực Quản trị danh mục (lỗi 403)")
    @Tag("smoke")
    void categories_studentRole_returnsForbidden() throws Exception {
        mockMvc.perform(get("/admin/catalog/categories").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-007 — Quản trị viên xem danh sách danh mục gói tư vấn")
    @Tag("smoke")
    void categories_adminRole_rendersListAndForm() throws Exception {
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());

        mockMvc.perform(get("/admin/catalog/categories").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/categories"))
                .andExpect(model().attributeExists("categories", "categoryForm"));
    }

    @Test
    @DisplayName("TC-ADM-007 — Trả lỗi 404 khi sửa danh mục không tồn tại")
    @Tag("regression")
    void editCategory_notFound_returns404() throws Exception {
        when(adminCatalogService.findCategoryById(99)).thenReturn(Optional.empty());

        mockMvc.perform(get("/admin/catalog/categories/99/edit").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("TC-ADM-007 — Báo lỗi khi tạo danh mục bị thiếu tên tiếng Anh")
    @Tag("regression")
    void saveCategory_missingEnName_returnsFormWithErrors() throws Exception {
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());

        mockMvc.perform(post("/admin/catalog/categories")
                        .param("code", "new-cat")
                        .param("active", "true")
                        .param("nameVi", "Danh mục mới")
                        .param("nameEn", "")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/categories"))
                .andExpect(model().attributeHasFieldErrors("categoryForm", "nameEn"));

        verify(adminCatalogService, never()).saveCategory(any());
    }

    @Test
    @DisplayName("TC-ADM-007 — Báo lỗi ngay tại ô Mã khi tạo danh mục bị trùng mã")
    @Tag("regression")
    void saveCategory_duplicateCode_returnsFieldError() throws Exception {
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());
        doThrow(new DuplicateKeyException("duplicate code")).when(adminCatalogService).saveCategory(any());

        mockMvc.perform(post("/admin/catalog/categories")
                        .param("code", "career")
                        .param("active", "true")
                        .param("nameVi", "Nghề nghiệp")
                        .param("nameEn", "Career")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/categories"))
                .andExpect(model().attributeHasFieldErrors("categoryForm", "code"));
    }

    @Test
    @DisplayName("TC-ADM-007 — Lưu danh mục song ngữ Việt–Anh hợp lệ thành công")
    @Tag("smoke")
    void saveCategory_valid_redirectsWithFlash() throws Exception {
        when(adminCatalogService.saveCategory(any())).thenReturn(4);

        mockMvc.perform(post("/admin/catalog/categories")
                        .param("code", "mentoring")
                        .param("active", "true")
                        .param("nameVi", "Cố vấn")
                        .param("descriptionVi", "Mô tả")
                        .param("nameEn", "Mentoring")
                        .param("descriptionEn", "Description")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog/categories"))
                .andExpect(flash().attribute("catalogSaved", true));
    }

    @Test
    @DisplayName("TC-ADM-015 — Chặn bật/tắt trạng thái danh mục khi thiếu mã bảo mật form (CSRF)")
    @Tag("regression")
    void toggleCategoryActive_missingCsrf_returnsForbidden() throws Exception {
        mockMvc.perform(post("/admin/catalog/categories/1/toggle-active")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("TC-ADM-008 — Quản trị viên xem danh sách hồ sơ chuyên viên")
    @Tag("smoke")
    void consultants_adminRole_rendersListAndForm() throws Exception {
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());
        when(adminCatalogService.findLinkableAccounts()).thenReturn(List.of());

        mockMvc.perform(get("/admin/catalog/consultants").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/consultants"))
                .andExpect(model().attributeExists("consultants", "consultantForm", "linkableAccounts"));
    }

    @Test
    @DisplayName("TC-ADM-008 — Báo lỗi khi hồ sơ chuyên viên thiếu chuyên môn tiếng Anh")
    @Tag("regression")
    void saveConsultant_missingSpecialtyEn_returnsFormWithErrors() throws Exception {
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());
        when(adminCatalogService.findLinkableAccounts()).thenReturn(List.of());

        mockMvc.perform(post("/admin/catalog/consultants")
                        .param("code", "consultant-04")
                        .param("fullName", "Phạm Minh Tâm")
                        .param("specialtyVi", "Hướng nghiệp")
                        .param("introductionVi", "Giới thiệu VI")
                        .param("specialtyEn", "")
                        .param("introductionEn", "Intro EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/consultants"))
                .andExpect(model().attributeHasFieldErrors("consultantForm", "specialtyEn"));

        verify(adminCatalogService, never()).saveConsultant(any());
    }

    @Test
    @DisplayName("TC-ADM-009 — Báo lỗi đúng tại ô chọn Tài khoản khi tài khoản đã gắn cho chuyên viên khác")
    @Tag("regression")
    void saveConsultant_duplicateLinkedAccount_returnsFieldErrorOnAccountId() throws Exception {
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());
        when(adminCatalogService.findLinkableAccounts()).thenReturn(List.of());
        doThrow(new ConsultantAccountAlreadyLinkedException(20L)).when(adminCatalogService).saveConsultant(any());

        mockMvc.perform(post("/admin/catalog/consultants")
                        .param("code", "consultant-04")
                        .param("fullName", "Phạm Minh Tâm")
                        .param("active", "true")
                        .param("accountId", "20")
                        .param("specialtyVi", "Hướng nghiệp")
                        .param("introductionVi", "Giới thiệu VI")
                        .param("specialtyEn", "Career coaching")
                        .param("introductionEn", "Intro EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/consultants"))
                .andExpect(model().attributeHasFieldErrors("consultantForm", "accountId"));
    }

    @Test
    @DisplayName("TC-ADM-008 — Lưu hồ sơ chuyên viên hợp lệ và chuyển hướng kèm thông báo")
    @Tag("smoke")
    void saveConsultant_valid_redirectsWithFlash() throws Exception {
        when(adminCatalogService.saveConsultant(any())).thenReturn(4);

        mockMvc.perform(post("/admin/catalog/consultants")
                        .param("code", "consultant-04")
                        .param("fullName", "Phạm Minh Tâm")
                        .param("active", "true")
                        .param("specialtyVi", "Hướng nghiệp")
                        .param("introductionVi", "Giới thiệu VI")
                        .param("specialtyEn", "Career coaching")
                        .param("introductionEn", "Intro EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog/consultants"))
                .andExpect(flash().attribute("catalogSaved", true));
    }

    @Test
    @DisplayName("TC-ADM-010 — Quản trị viên xem danh sách gói tư vấn")
    @Tag("smoke")
    void packages_adminRole_rendersListAndForm() throws Exception {
        when(adminCatalogService.findAllPackages()).thenReturn(List.of());
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());

        mockMvc.perform(get("/admin/catalog/packages").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/packages"))
                .andExpect(model().attributeExists("packages", "categories", "consultants", "packageForm"));
    }

    @Test
    @DisplayName("TC-ADM-011 — Chặn đường dẫn ảnh bên ngoài /images/ hoặc chứa ký tự thoát thư mục (..)")
    @Tag("regression")
    void savePackage_invalidImageUrl_returnsFormWithErrors() throws Exception {
        when(adminCatalogService.findAllPackages()).thenReturn(List.of());
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());

        mockMvc.perform(post("/admin/catalog/packages")
                        .param("code", "package-07")
                        .param("categoryId", "1")
                        .param("consultantId", "1")
                        .param("price", "400000")
                        .param("durationMinutes", "60")
                        .param("imageUrl", "https://external.example/evil.png")
                        .param("nameVi", "Gói mới")
                        .param("descriptionVi", "Mô tả VI")
                        .param("nameEn", "New package")
                        .param("descriptionEn", "Desc EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/packages"))
                .andExpect(model().attributeHasFieldErrors("packageForm", "imageUrl"));

        verify(adminCatalogService, never()).savePackage(any());
    }

    @Test
    @DisplayName("TC-ADM-010 — Lưu gói tư vấn song ngữ Việt–Anh hợp lệ thành công")
    @Tag("smoke")
    void savePackage_valid_redirectsWithFlash() throws Exception {
        when(adminCatalogService.savePackage(any())).thenReturn(7);

        mockMvc.perform(post("/admin/catalog/packages")
                        .param("code", "package-07")
                        .param("categoryId", "1")
                        .param("consultantId", "1")
                        .param("price", "400000")
                        .param("durationMinutes", "60")
                        .param("imageUrl", "/images/career.svg")
                        .param("active", "true")
                        .param("featured", "true")
                        .param("nameVi", "Gói mới")
                        .param("descriptionVi", "Mô tả VI")
                        .param("nameEn", "New package")
                        .param("descriptionEn", "Desc EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog/packages"))
                .andExpect(flash().attribute("catalogSaved", true));
    }

    @Test
    @DisplayName("TC-ADM-012 — Tải lên ảnh gói tư vấn hợp lệ và lưu vào /images/uploads/")
    @Tag("smoke")
    void savePackage_validUploadedImage_storesImageAndSavesPackage() throws Exception {
        MockMultipartFile imageFile = new MockMultipartFile(
                "imageFile", "cover.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        when(imageStorageService.validatePackageImage(any())).thenReturn(".png");
        when(imageStorageService.storePackageImage(any())).thenReturn("/images/uploads/cover.png");
        when(adminCatalogService.savePackage(any())).thenReturn(8);

        mockMvc.perform(multipart("/admin/catalog/packages")
                        .file(imageFile)
                        .param("code", "package-08")
                        .param("categoryId", "1")
                        .param("consultantId", "1")
                        .param("price", "420000")
                        .param("durationMinutes", "60")
                        .param("imageUrl", "/images/career.svg")
                        .param("active", "true")
                        .param("nameVi", "Gói upload ảnh")
                        .param("descriptionVi", "Mô tả VI")
                        .param("nameEn", "Uploaded image package")
                        .param("descriptionEn", "Desc EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog/packages"))
                .andExpect(flash().attribute("catalogSaved", true));

        verify(imageStorageService).storePackageImage(any());
        verify(adminCatalogService).savePackage(any());
    }

    @Test
    @DisplayName("TC-ADM-013 — Từ chối tệp ảnh sai định dạng hoặc giả mạo và báo lỗi tại ô Ảnh")
    @Tag("regression")
    void savePackage_invalidUploadedImage_returnsFormWithErrors() throws Exception {
        MockMultipartFile invalidFile = new MockMultipartFile(
                "imageFile", "evil.svg", "image/svg+xml", "<svg></svg>".getBytes());
        when(adminCatalogService.findAllPackages()).thenReturn(List.of());
        when(adminCatalogService.findAllCategories()).thenReturn(List.of());
        when(adminCatalogService.findAllConsultants()).thenReturn(List.of());
        doThrow(new InvalidImageException("admin.catalog.package.image.invalidType"))
                .when(imageStorageService)
                .validatePackageImage(any());

        mockMvc.perform(multipart("/admin/catalog/packages")
                        .file(invalidFile)
                        .param("code", "package-08")
                        .param("categoryId", "1")
                        .param("consultantId", "1")
                        .param("price", "420000")
                        .param("durationMinutes", "60")
                        .param("imageUrl", "/images/career.svg")
                        .param("nameVi", "Gói lỗi ảnh")
                        .param("descriptionVi", "Mô tả VI")
                        .param("nameEn", "Bad image package")
                        .param("descriptionEn", "Desc EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/packages"))
                .andExpect(model().attributeHasFieldErrors("packageForm", "imageUrl"));

        verify(adminCatalogService, never()).savePackage(any());
    }

    @Test
    @DisplayName("TC-ADM-014 — Xử lý êm ái khi tải ảnh vượt quá 2MB mà không sập trang (chuyển hướng kèm cảnh báo)")
    @Tag("regression")
    void savePackage_maxUploadSizeExceeded_redirectsWithFlash() throws Exception {
        MockMultipartFile oversized = new MockMultipartFile(
                "imageFile", "big.png", "image/png", new byte[] {1, 2, 3});
        doThrow(new MaxUploadSizeExceededException(10L * 1024 * 1024))
                .when(imageStorageService)
                .validatePackageImage(any());

        mockMvc.perform(multipart("/admin/catalog/packages")
                        .file(oversized)
                        .param("code", "package-09")
                        .param("categoryId", "1")
                        .param("consultantId", "1")
                        .param("price", "420000")
                        .param("durationMinutes", "60")
                        .param("imageUrl", "/images/career.svg")
                        .param("nameVi", "Gói ảnh lớn")
                        .param("descriptionVi", "Mô tả VI")
                        .param("nameEn", "Big image package")
                        .param("descriptionEn", "Desc EN")
                        .with(csrf())
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/catalog/packages"))
                .andExpect(flash().attribute("catalogImageTooLarge", true));
    }
}
