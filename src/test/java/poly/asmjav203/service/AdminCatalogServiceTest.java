package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.model.AdminCategoryForm;
import poly.asmjav203.model.AdminConsultantForm;
import poly.asmjav203.model.AdminPackageForm;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.service.AdminCatalogService.ConsultantAccountAlreadyLinkedException;
import poly.asmjav203.service.AdminCatalogService.ConsultantAccountNotFoundException;

class AdminCatalogServiceTest {
    private CategoryRepository categoryRepository;
    private ConsultantRepository consultantRepository;
    private PackageRepository packageRepository;
    private AccountRepository accountRepository;
    private RoleRepository roleRepository;
    private NotificationService notificationService;
    private AdminCatalogService adminCatalogService;

    @BeforeEach
    void setUp() {
        categoryRepository = mock(CategoryRepository.class);
        consultantRepository = mock(ConsultantRepository.class);
        packageRepository = mock(PackageRepository.class);
        accountRepository = mock(AccountRepository.class);
        roleRepository = mock(RoleRepository.class);
        notificationService = mock(NotificationService.class);
        adminCatalogService = new AdminCatalogService(
                categoryRepository,
                consultantRepository,
                packageRepository,
                accountRepository,
                roleRepository,
                notificationService);
    }

    @Test
    @DisplayName("TC-ADM-007 — Tạo mới danh mục kèm đầy đủ bản dịch tiếng Việt và tiếng Anh")
    @Tag("smoke")
    void saveCategory_create_insertsCategoryAndBothTranslations() {
        AdminCategoryForm form = new AdminCategoryForm();
        form.setCode("  INTERVIEW-PREP  ");
        form.setActive(true);
        form.setNameVi("  Luyện phỏng vấn  ");
        form.setDescriptionVi("   ");
        form.setNameEn("  Interview prep  ");
        form.setDescriptionEn("  Description EN  ");

        when(categoryRepository.saveAndFlush(any(CategoryEntity.class))).thenAnswer(invocation -> {
            CategoryEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(7);
            }
            return entity;
        });

        int id = adminCatalogService.saveCategory(form);

        assertEquals(7, id);
    }

    @Test
    @DisplayName("TC-ADM-008 — Cập nhật hồ sơ chuyên viên hiện có kèm bản dịch Việt–Anh")
    @Tag("smoke")
    void saveConsultant_update_updatesBaseAndTranslations() {
        ConsultantEntity existing = new ConsultantEntity();
        existing.setId(2);
        when(consultantRepository.findById(2)).thenReturn(Optional.of(existing));
        when(consultantRepository.saveAndFlush(existing)).thenReturn(existing);

        AdminConsultantForm form = new AdminConsultantForm();
        form.setId(2);
        form.setCode("Consultant-02");
        form.setFullName("  Trần Quốc Bảo  ");
        form.setActive(true);
        form.setSpecialtyVi("Kế hoạch học tập");
        form.setIntroductionVi("Giới thiệu VI");
        form.setSpecialtyEn("Study planning");
        form.setIntroductionEn("Introduction EN");

        int id = adminCatalogService.saveConsultant(form);

        assertEquals(2, id);
        assertEquals("consultant-02", existing.getCode());
        assertEquals("Trần Quốc Bảo", existing.getFullName());
        assertEquals(2, existing.getTranslations().size());
    }

    @Test
    @DisplayName("TC-ADM-008 — Báo lỗi an toàn khi cập nhật hồ sơ chuyên viên không tồn tại")
    @Tag("regression")
    void saveConsultant_updateMissing_throwsIllegalArgumentException() {
        AdminConsultantForm form = new AdminConsultantForm();
        form.setId(99);
        form.setCode("missing");
        form.setFullName("Missing");
        when(consultantRepository.findById(99)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> adminCatalogService.saveConsultant(form));
    }

    @Test
    @DisplayName("TC-ADM-008 — Liên kết tài khoản cho chuyên viên và tự động cấp quyền Chuyên viên")
    @Tag("smoke")
    void saveConsultant_withAccountId_linksAccountAndGrantsConsultantRole() {
        ConsultantEntity existing = new ConsultantEntity();
        existing.setId(3);
        AccountEntity account = new AccountEntity();
        account.setId(20L);
        account.setEmail("consultant@example.test");
        RoleEntity consultantRole = new RoleEntity();
        consultantRole.setId(3);
        consultantRole.setCode("CONSULTANT");

        when(consultantRepository.findById(3)).thenReturn(Optional.of(existing));
        when(consultantRepository.existsByAccountIdAndIdNot(20L, 3)).thenReturn(false);
        when(accountRepository.findWithRolesById(20L)).thenReturn(Optional.of(account));
        when(roleRepository.findByCode("CONSULTANT")).thenReturn(Optional.of(consultantRole));
        when(consultantRepository.saveAndFlush(existing)).thenReturn(existing);

        AdminConsultantForm form = new AdminConsultantForm();
        form.setId(3);
        form.setCode("consultant-03");
        form.setFullName("Lê Thu Hà");
        form.setActive(true);
        form.setAccountId(20L);
        form.setSpecialtyVi("Kỹ năng mềm");
        form.setIntroductionVi("Giới thiệu");
        form.setSpecialtyEn("Soft skills");
        form.setIntroductionEn("Intro");

        int id = adminCatalogService.saveConsultant(form);

        assertEquals(3, id);
        assertEquals(account, existing.getAccount());
        assertTrue(account.getRoles().contains(consultantRole));
        verify(accountRepository).save(account);
    }

    @Test
    @DisplayName("TC-ADM-009 — Chặn gắn một tài khoản cho hai chuyên viên hoặc gắn tài khoản không tồn tại")
    @Tag("regression")
    void saveConsultant_duplicateOrMissingAccount_throwsSpecificException() {
        ConsultantEntity existing = new ConsultantEntity();
        existing.setId(3);
        when(consultantRepository.findById(3)).thenReturn(Optional.of(existing));
        when(consultantRepository.existsByAccountIdAndIdNot(20L, 3)).thenReturn(true);

        AdminConsultantForm duplicateForm = new AdminConsultantForm();
        duplicateForm.setId(3);
        duplicateForm.setCode("consultant-03");
        duplicateForm.setFullName("Lê Thu Hà");
        duplicateForm.setAccountId(20L);

        assertThrows(
                ConsultantAccountAlreadyLinkedException.class,
                () -> adminCatalogService.saveConsultant(duplicateForm));

        when(consultantRepository.existsByAccountIdAndIdNot(99L, 3)).thenReturn(false);
        when(accountRepository.findWithRolesById(99L)).thenReturn(Optional.empty());
        duplicateForm.setAccountId(99L);

        assertThrows(
                ConsultantAccountNotFoundException.class,
                () -> adminCatalogService.saveConsultant(duplicateForm));
    }

    @Test
    @DisplayName("TC-ADM-010 — Tạo gói tư vấn mới đang mở bán kèm bản dịch Việt–Anh và thông báo tới Sinh viên")
    @Tag("smoke")
    void savePackage_createActive_insertsTranslationsAndNotifiesStudents() {
        AdminPackageForm form = new AdminPackageForm();
        form.setCode("PACKAGE-07");
        form.setCategoryId(1);
        form.setConsultantId(1);
        form.setPrice(BigDecimal.valueOf(420000));
        form.setDurationMinutes(60);
        form.setImageUrl("  /images/career.svg  ");
        form.setActive(true);
        form.setFeatured(true);
        form.setNameVi("Định hướng thực tập");
        form.setDescriptionVi("Mô tả gói VI");
        form.setNameEn("Internship guidance");
        form.setDescriptionEn("Package EN");

        when(categoryRepository.getReferenceById(1)).thenReturn(new CategoryEntity());
        when(consultantRepository.getReferenceById(1)).thenReturn(new ConsultantEntity());
        when(packageRepository.saveAndFlush(any(PackageEntity.class))).thenAnswer(invocation -> {
            PackageEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(9);
            }
            return entity;
        });

        int id = adminCatalogService.savePackage(form);

        assertEquals(9, id);
        verify(notificationService).notifyRole(
                eq("STUDENT"),
                eq("PACKAGE_CREATED"),
                contains("Định hướng thực tập"),
                contains("Internship guidance"),
                eq("/consultation/detail/9"));
    }

    @Test
    @DisplayName("TC-ADM-010 — Không gửi thông báo làm phiền khi chỉ chỉnh sửa gói tư vấn đã có")
    @Tag("regression")
    void savePackage_updateExisting_doesNotNotifyStudents() {
        PackageEntity existing = new PackageEntity();
        existing.setId(9);
        when(packageRepository.findById(9)).thenReturn(Optional.of(existing));
        when(categoryRepository.getReferenceById(1)).thenReturn(new CategoryEntity());
        when(consultantRepository.getReferenceById(1)).thenReturn(new ConsultantEntity());
        when(packageRepository.saveAndFlush(existing)).thenReturn(existing);

        AdminPackageForm form = new AdminPackageForm();
        form.setId(9);
        form.setCode("package-07");
        form.setCategoryId(1);
        form.setConsultantId(1);
        form.setImageUrl("/images/career.svg");
        form.setActive(true);
        form.setNameVi("Tên mới");
        form.setDescriptionVi("Mô tả mới");
        form.setNameEn("New name");
        form.setDescriptionEn("New desc");

        adminCatalogService.savePackage(form);

        verify(notificationService, never()).notifyRole(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("TC-ADM-015 — Bật/tắt trạng thái hoạt động của gói tư vấn và bỏ qua an toàn khi mã không tồn tại")
    @Tag("regression")
    void togglePackageActive_togglesAndSavesOrReturnsFalse() {
        PackageEntity pkg = new PackageEntity();
        pkg.setId(1);
        pkg.setActive(true);
        when(packageRepository.findById(1)).thenReturn(Optional.of(pkg));
        when(packageRepository.findById(999)).thenReturn(Optional.empty());

        assertTrue(adminCatalogService.togglePackageActive(1));
        assertFalse(pkg.isActive());
        verify(packageRepository).save(pkg);
        assertFalse(adminCatalogService.togglePackageActive(999));
    }
}
