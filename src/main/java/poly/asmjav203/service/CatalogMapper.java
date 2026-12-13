package poly.asmjav203.service;

import java.util.Map;
import java.util.Optional;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.CategoryTranslationEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.ConsultantTranslationEntity;
import poly.asmjav203.entity.LocalizedTranslation;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.PackageTranslationEntity;
import poly.asmjav203.entity.ShoppingCartItemEntity;
import poly.asmjav203.model.AdminCategoryForm;
import poly.asmjav203.model.AdminConsultantForm;
import poly.asmjav203.model.AdminPackageForm;
import poly.asmjav203.model.CartItem;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.support.Languages;

/** Single place converting catalog JPA entities into localized student models and bilingual admin forms. */
final class CatalogMapper {
    private CatalogMapper() {
    }

    static ConsultationCategory toCategory(CategoryEntity entity, String language) {
        Optional<CategoryTranslationEntity> translation =
                LocalizedTranslation.findWithFallback(entity.getTranslations(), language);
        String name = translation.map(CategoryTranslationEntity::getName).orElse(entity.getCode());
        String description = translation.map(CategoryTranslationEntity::getDescription).orElse("");
        return new ConsultationCategory(entity.getId(), name, description);
    }

    static Consultant toConsultant(ConsultantEntity entity, String language) {
        Optional<ConsultantTranslationEntity> translation =
                LocalizedTranslation.findWithFallback(entity.getTranslations(), language);
        String specialty = translation.map(ConsultantTranslationEntity::getSpecialty).orElse("");
        String introduction = translation.map(ConsultantTranslationEntity::getIntroduction).orElse("");
        return new Consultant(entity.getId(), entity.getFullName(), specialty, introduction);
    }

    static ConsultationPackage toPackage(PackageEntity entity, String language, Map<Integer, Integer> bookingCounts) {
        Optional<PackageTranslationEntity> translation =
                LocalizedTranslation.findWithFallback(entity.getTranslations(), language);
        String name = translation.map(PackageTranslationEntity::getName).orElse(entity.getCode());
        String description = translation.map(PackageTranslationEntity::getDescription).orElse("");
        int count = bookingCounts.getOrDefault(entity.getId(), 0);
        return new ConsultationPackage(
                entity.getId(),
                name,
                entity.getImageUrl(),
                toCategory(entity.getCategory(), language),
                toConsultant(entity.getConsultant(), language),
                entity.getPrice(),
                entity.getDurationMinutes(),
                entity.isActive(),
                description,
                entity.isFeatured(),
                count);
    }

    static CartItem toCartItem(ShoppingCartItemEntity entity, String language) {
        PackageEntity pkg = entity.getConsultationPackage();
        String packageName = LocalizedTranslation.findWithFallback(pkg.getTranslations(), language)
                .map(PackageTranslationEntity::getName)
                .orElse(pkg.getCode());
        String categoryName = LocalizedTranslation.findWithFallback(pkg.getCategory().getTranslations(), language)
                .map(CategoryTranslationEntity::getName)
                .orElse(pkg.getCategory().getCode());
        return new CartItem(
                entity.getId(),
                pkg.getId(),
                pkg.getConsultant().getId(),
                packageName,
                pkg.getImageUrl(),
                categoryName,
                pkg.getConsultant().getFullName(),
                pkg.getPrice(),
                pkg.getDurationMinutes(),
                pkg.isBookable());
    }

    static AdminCategoryForm toAdminCategoryForm(CategoryEntity entity) {
        AdminCategoryForm form = new AdminCategoryForm();
        form.setId(entity.getId());
        form.setCode(entity.getCode());
        form.setActive(entity.isActive());
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.VI).ifPresent(vi -> {
            form.setNameVi(vi.getName());
            form.setDescriptionVi(vi.getDescription());
        });
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.EN).ifPresent(en -> {
            form.setNameEn(en.getName());
            form.setDescriptionEn(en.getDescription());
        });
        return form;
    }

    static AdminConsultantForm toAdminConsultantForm(ConsultantEntity entity) {
        AdminConsultantForm form = new AdminConsultantForm();
        form.setId(entity.getId());
        form.setCode(entity.getCode());
        form.setFullName(entity.getFullName());
        form.setActive(entity.isActive());
        if (entity.getAccount() != null) {
            form.setAccountId(entity.getAccount().getId());
            form.setAccountEmail(entity.getAccount().getEmail());
            form.setAccountFullName(entity.getAccount().getFullName());
        }
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.VI).ifPresent(vi -> {
            form.setSpecialtyVi(vi.getSpecialty());
            form.setIntroductionVi(vi.getIntroduction());
        });
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.EN).ifPresent(en -> {
            form.setSpecialtyEn(en.getSpecialty());
            form.setIntroductionEn(en.getIntroduction());
        });
        return form;
    }

    static AdminPackageForm toAdminPackageForm(PackageEntity entity) {
        AdminPackageForm form = new AdminPackageForm();
        form.setId(entity.getId());
        form.setCode(entity.getCode());
        form.setCategoryId(entity.getCategory().getId());
        form.setConsultantId(entity.getConsultant().getId());
        form.setPrice(entity.getPrice());
        form.setDurationMinutes(entity.getDurationMinutes());
        form.setImageUrl(entity.getImageUrl());
        form.setActive(entity.isActive());
        form.setFeatured(entity.isFeatured());
        form.setCategoryName(LocalizedTranslation.findExact(entity.getCategory().getTranslations(), Languages.VI)
                .map(CategoryTranslationEntity::getName)
                .orElse(entity.getCategory().getCode()));
        form.setConsultantName(entity.getConsultant().getFullName());
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.VI).ifPresent(vi -> {
            form.setNameVi(vi.getName());
            form.setDescriptionVi(vi.getDescription());
        });
        LocalizedTranslation.findExact(entity.getTranslations(), Languages.EN).ifPresent(en -> {
            form.setNameEn(en.getName());
            form.setDescriptionEn(en.getDescription());
        });
        return form;
    }
}
