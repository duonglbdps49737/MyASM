package poly.asmjav203.service;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.CatalogItemEntity;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.model.AccountRoleSummary;
import poly.asmjav203.model.AdminCategoryForm;
import poly.asmjav203.model.AdminConsultantForm;
import poly.asmjav203.model.AdminPackageForm;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.CategoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.RoleRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Texts;

/** Admin-side CRUD for catalog categories, consultants and consultation packages backed by JpaRepository. */
@Service
public class AdminCatalogService {
    private final CategoryRepository categoryRepository;
    private final ConsultantRepository consultantRepository;
    private final PackageRepository packageRepository;
    private final AccountRepository accountRepository;
    private final RoleRepository roleRepository;
    private final NotificationService notificationService;

    public AdminCatalogService(
            CategoryRepository categoryRepository,
            ConsultantRepository consultantRepository,
            PackageRepository packageRepository,
            AccountRepository accountRepository,
            RoleRepository roleRepository,
            NotificationService notificationService) {
        this.categoryRepository = categoryRepository;
        this.consultantRepository = consultantRepository;
        this.packageRepository = packageRepository;
        this.accountRepository = accountRepository;
        this.roleRepository = roleRepository;
        this.notificationService = notificationService;
    }

    // ---------------------------------------------------------------- categories

    @Transactional(readOnly = true)
    public List<AdminCategoryForm> findAllCategories() {
        return categoryRepository.findAllByOrderByIdAsc().stream()
                .map(CatalogMapper::toAdminCategoryForm)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<AdminCategoryForm> findCategoryById(int id) {
        return categoryRepository.findById(id).map(CatalogMapper::toAdminCategoryForm);
    }

    @Transactional
    public int saveCategory(AdminCategoryForm form) {
        CategoryEntity entity = loadOrCreate(form.getId(), "Category", categoryRepository, CategoryEntity::new);
        entity.setCode(Texts.lower(form.getCode()));
        entity.setActive(form.isActive());
        CategoryEntity saved = saveUnique(categoryRepository, entity);

        saved.upsertTranslation(Languages.VI, Texts.trimToEmpty(form.getNameVi()), Texts.trimToNull(form.getDescriptionVi()));
        saved.upsertTranslation(Languages.EN, Texts.trimToEmpty(form.getNameEn()), Texts.trimToNull(form.getDescriptionEn()));
        return saveUnique(categoryRepository, saved).getId();
    }

    @Transactional
    public boolean toggleCategoryActive(int id) {
        return toggleActive(categoryRepository, id);
    }

    // ---------------------------------------------------------------- consultants

    @Transactional(readOnly = true)
    public List<AdminConsultantForm> findAllConsultants() {
        return consultantRepository.findAllByOrderByIdAsc().stream()
                .map(CatalogMapper::toAdminConsultantForm)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<AdminConsultantForm> findConsultantById(int id) {
        return consultantRepository.findWithAccountById(id).map(CatalogMapper::toAdminConsultantForm);
    }

    @Transactional(readOnly = true)
    public List<AccountRoleSummary> findLinkableAccounts() {
        return accountRepository.searchWithRoles(null).stream()
                .map(AdminAccountService::toSummary)
                .toList();
    }

    @Transactional
    public int saveConsultant(AdminConsultantForm form) {
        ConsultantEntity entity = loadOrCreate(form.getId(), "Consultant", consultantRepository, ConsultantEntity::new);
        entity.setCode(Texts.lower(form.getCode()));
        entity.setFullName(Texts.trimToEmpty(form.getFullName()));
        entity.setActive(form.isActive());
        entity.setAccount(resolveLinkedAccount(form.getId(), form.getAccountId()));
        ConsultantEntity saved = saveUnique(consultantRepository, entity);

        saved.upsertTranslation(
                Languages.VI, Texts.trimToEmpty(form.getSpecialtyVi()), Texts.trimToEmpty(form.getIntroductionVi()));
        saved.upsertTranslation(
                Languages.EN, Texts.trimToEmpty(form.getSpecialtyEn()), Texts.trimToEmpty(form.getIntroductionEn()));
        return saveUnique(consultantRepository, saved).getId();
    }

    @Transactional
    public boolean toggleConsultantActive(int id) {
        return toggleActive(consultantRepository, id);
    }

    // ---------------------------------------------------------------- packages

    @Transactional(readOnly = true)
    public List<AdminPackageForm> findAllPackages() {
        return packageRepository.findAllByOrderByIdAsc().stream()
                .map(CatalogMapper::toAdminPackageForm)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<AdminPackageForm> findPackageById(int id) {
        return packageRepository.findById(id).map(CatalogMapper::toAdminPackageForm);
    }

    @Transactional
    public int savePackage(AdminPackageForm form) {
        boolean isNew = form.getId() == null;
        PackageEntity entity = loadOrCreate(form.getId(), "Package", packageRepository, PackageEntity::new);
        entity.setCode(Texts.lower(form.getCode()));
        entity.setCategory(categoryRepository.getReferenceById(form.getCategoryId()));
        entity.setConsultant(consultantRepository.getReferenceById(form.getConsultantId()));
        entity.setPrice(form.getPrice());
        entity.setDurationMinutes(form.getDurationMinutes());
        entity.setImageUrl(Texts.trimToEmpty(form.getImageUrl()));
        entity.setActive(form.isActive());
        entity.setFeatured(form.isFeatured());
        PackageEntity saved = saveUnique(packageRepository, entity);

        String nameVi = Texts.trimToEmpty(form.getNameVi());
        String nameEn = Texts.trimToEmpty(form.getNameEn());
        saved.upsertTranslation(Languages.VI, nameVi, Texts.trimToEmpty(form.getDescriptionVi()));
        saved.upsertTranslation(Languages.EN, nameEn, Texts.trimToEmpty(form.getDescriptionEn()));
        int id = saveUnique(packageRepository, saved).getId();

        if (isNew && form.isActive()) {
            notificationService.notifyRole(
                    AccountService.DEFAULT_ROLE,
                    "PACKAGE_CREATED",
                    "Gói tư vấn \"" + nameVi + "\" vừa được thêm vào.",
                    "Consultation package \"" + nameEn + "\" was just added.",
                    "/consultation/detail/" + id);
        }
        return id;
    }

    @Transactional
    public boolean togglePackageActive(int id) {
        return toggleActive(packageRepository, id);
    }

    // ---------------------------------------------------------------- shared helpers

    private static <E extends CatalogItemEntity> E loadOrCreate(
            Integer existingId, String entityName, JpaRepository<E, Integer> repository, Supplier<E> factory) {
        if (existingId == null) {
            return factory.get();
        }
        return repository.findById(existingId)
                .orElseThrow(() -> new IllegalArgumentException(entityName + " not found: " + existingId));
    }

    private static <E extends CatalogItemEntity> E saveUnique(JpaRepository<E, Integer> repository, E entity) {
        try {
            return repository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateKeyException("Duplicate code: " + entity.getCode(), exception);
        }
    }

    private AccountEntity resolveLinkedAccount(Integer consultantId, Long accountId) {
        if (accountId == null) {
            return null;
        }
        boolean alreadyLinked = consultantId == null
                ? consultantRepository.existsByAccountId(accountId)
                : consultantRepository.existsByAccountIdAndIdNot(accountId, consultantId);
        if (alreadyLinked) {
            throw new ConsultantAccountAlreadyLinkedException(accountId);
        }
        AccountEntity account = accountRepository.findWithRolesById(accountId)
                .orElseThrow(() -> new ConsultantAccountNotFoundException(accountId));
        boolean hasConsultantRole = account.getRoles().stream()
                .anyMatch(role -> AdminAccountService.CONSULTANT_ROLE.equals(role.getCode()));
        if (!hasConsultantRole) {
            roleRepository.findByCode(AdminAccountService.CONSULTANT_ROLE).ifPresent(role -> {
                account.getRoles().add(role);
                accountRepository.save(account);
            });
        }
        return account;
    }

    private static <E extends CatalogItemEntity> boolean toggleActive(JpaRepository<E, Integer> repository, int id) {
        return repository.findById(id)
                .map(entity -> {
                    entity.setActive(!entity.isActive());
                    repository.save(entity);
                    return true;
                })
                .orElse(false);
    }

    public static final class ConsultantAccountAlreadyLinkedException extends RuntimeException {
        public ConsultantAccountAlreadyLinkedException(Long accountId) {
            super("Account is already linked to another consultant: " + accountId);
        }
    }

    public static final class ConsultantAccountNotFoundException extends RuntimeException {
        public ConsultantAccountNotFoundException(Long accountId) {
            super("Account not found: " + accountId);
        }
    }
}
