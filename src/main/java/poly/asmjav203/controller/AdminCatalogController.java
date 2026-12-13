package poly.asmjav203.controller;

import jakarta.validation.Valid;
import java.io.IOException;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.AdminCategoryForm;
import poly.asmjav203.model.AdminConsultantForm;
import poly.asmjav203.model.AdminPackageForm;
import poly.asmjav203.service.AdminCatalogService;
import poly.asmjav203.service.AdminCatalogService.ConsultantAccountAlreadyLinkedException;
import poly.asmjav203.service.AdminCatalogService.ConsultantAccountNotFoundException;
import poly.asmjav203.service.ImageStorageService;
import poly.asmjav203.service.ImageStorageService.InvalidImageException;

@Controller
@RequestMapping("/admin/catalog")
public class AdminCatalogController {
    private static final String CATEGORIES_VIEW = "admin/catalog/categories";
    private static final String CONSULTANTS_VIEW = "admin/catalog/consultants";
    private static final String PACKAGES_VIEW = "admin/catalog/packages";

    private final AdminCatalogService adminCatalogService;
    private final ImageStorageService imageStorageService;

    public AdminCatalogController(
            AdminCatalogService adminCatalogService,
            ImageStorageService imageStorageService) {
        this.adminCatalogService = adminCatalogService;
        this.imageStorageService = imageStorageService;
    }

    @GetMapping
    public String index() {
        return "redirect:/admin/catalog/packages";
    }

    // ---------------------------------------------------------------- categories

    @GetMapping("/categories")
    public String categories(Model model) {
        return renderList(model, "categoryForm", AdminCategoryForm::new, () -> addCategories(model), CATEGORIES_VIEW);
    }

    @GetMapping("/categories/{id}/edit")
    public String editCategory(@PathVariable int id, Model model) {
        return renderEdit(
                adminCatalogService.findCategoryById(id),
                model,
                "categoryForm",
                () -> addCategories(model),
                CATEGORIES_VIEW);
    }

    @PostMapping("/categories")
    public String saveCategory(
            @Valid @ModelAttribute("categoryForm") AdminCategoryForm categoryForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        return saveForm(
                bindingResult,
                () -> adminCatalogService.saveCategory(categoryForm),
                () -> addCategories(model),
                CATEGORIES_VIEW,
                redirectAttributes);
    }

    @PostMapping("/categories/{id}/toggle-active")
    public String toggleCategoryActive(@PathVariable int id, RedirectAttributes redirectAttributes) {
        return toggleActive(adminCatalogService.toggleCategoryActive(id), CATEGORIES_VIEW, redirectAttributes);
    }

    // ---------------------------------------------------------------- consultants

    @GetMapping("/consultants")
    public String consultants(Model model) {
        return renderList(
                model, "consultantForm", AdminConsultantForm::new, () -> addConsultantModelData(model), CONSULTANTS_VIEW);
    }

    @GetMapping("/consultants/{id}/edit")
    public String editConsultant(@PathVariable int id, Model model) {
        return renderEdit(
                adminCatalogService.findConsultantById(id),
                model,
                "consultantForm",
                () -> addConsultantModelData(model),
                CONSULTANTS_VIEW);
    }

    @PostMapping("/consultants")
    public String saveConsultant(
            @Valid @ModelAttribute("consultantForm") AdminConsultantForm consultantForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {
        return saveForm(
                bindingResult,
                () -> adminCatalogService.saveConsultant(consultantForm),
                () -> addConsultantModelData(model),
                CONSULTANTS_VIEW,
                redirectAttributes);
    }

    @PostMapping("/consultants/{id}/toggle-active")
    public String toggleConsultantActive(@PathVariable int id, RedirectAttributes redirectAttributes) {
        return toggleActive(adminCatalogService.toggleConsultantActive(id), CONSULTANTS_VIEW, redirectAttributes);
    }

    // ---------------------------------------------------------------- packages

    @GetMapping("/packages")
    public String packages(Model model) {
        return renderList(model, "packageForm", AdminPackageForm::new, () -> addPackageModelData(model), PACKAGES_VIEW);
    }

    @GetMapping("/packages/{id}/edit")
    public String editPackage(@PathVariable int id, Model model) {
        return renderEdit(
                adminCatalogService.findPackageById(id),
                model,
                "packageForm",
                () -> addPackageModelData(model),
                PACKAGES_VIEW);
    }

    @PostMapping("/packages")
    public String savePackage(
            @Valid @ModelAttribute("packageForm") AdminPackageForm packageForm,
            BindingResult bindingResult,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            Model model,
            RedirectAttributes redirectAttributes) {
        boolean hasUpload = imageFile != null && !imageFile.isEmpty();
        if (hasUpload) {
            try {
                imageStorageService.validatePackageImage(imageFile);
            } catch (InvalidImageException exception) {
                bindingResult.rejectValue("imageUrl", exception.getMessageKey());
            }
        }
        if (bindingResult.hasErrors()) {
            addPackageModelData(model);
            return PACKAGES_VIEW;
        }
        if (hasUpload) {
            try {
                packageForm.setImageUrl(imageStorageService.storePackageImage(imageFile));
            } catch (InvalidImageException exception) {
                bindingResult.rejectValue("imageUrl", exception.getMessageKey());
                addPackageModelData(model);
                return PACKAGES_VIEW;
            } catch (IOException exception) {
                bindingResult.rejectValue("imageUrl", "admin.catalog.package.image.uploadFailed");
                addPackageModelData(model);
                return PACKAGES_VIEW;
            }
        }
        return saveForm(
                bindingResult,
                () -> adminCatalogService.savePackage(packageForm),
                () -> addPackageModelData(model),
                PACKAGES_VIEW,
                redirectAttributes);
    }

    @PostMapping("/packages/{id}/toggle-active")
    public String togglePackageActive(@PathVariable int id, RedirectAttributes redirectAttributes) {
        return toggleActive(adminCatalogService.togglePackageActive(id), PACKAGES_VIEW, redirectAttributes);
    }

    // ---------------------------------------------------------------- shared handlers

    private String renderList(
            Model model, String formAttribute, Supplier<?> defaultForm, Runnable populateList, String view) {
        populateList.run();
        if (!model.containsAttribute(formAttribute)) {
            model.addAttribute(formAttribute, defaultForm.get());
        }
        return view;
    }

    private <T> String renderEdit(
            Optional<T> found, Model model, String formAttribute, Runnable populateList, String view) {
        T form = found.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        populateList.run();
        model.addAttribute(formAttribute, form);
        return view;
    }

    private String saveForm(
            BindingResult bindingResult,
            Runnable saveAction,
            Runnable populateList,
            String view,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateList.run();
            return view;
        }
        try {
            saveAction.run();
        } catch (DuplicateKeyException exception) {
            bindingResult.rejectValue("code", "admin.catalog.code.duplicate");
            populateList.run();
            return view;
        } catch (ConsultantAccountAlreadyLinkedException exception) {
            bindingResult.rejectValue("accountId", "admin.catalog.consultant.account.duplicate");
            populateList.run();
            return view;
        } catch (ConsultantAccountNotFoundException exception) {
            bindingResult.rejectValue("accountId", "admin.catalog.consultant.account.notFound");
            populateList.run();
            return view;
        }
        redirectAttributes.addFlashAttribute("catalogSaved", true);
        return "redirect:/" + view;
    }

    private String toggleActive(boolean updated, String view, RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(updated ? "catalogStatusUpdated" : "catalogNotFound", true);
        return "redirect:/" + view;
    }

    private void addCategories(Model model) {
        model.addAttribute("categories", adminCatalogService.findAllCategories());
    }

    private void addConsultants(Model model) {
        model.addAttribute("consultants", adminCatalogService.findAllConsultants());
    }

    private void addConsultantModelData(Model model) {
        addConsultants(model);
        model.addAttribute("linkableAccounts", adminCatalogService.findLinkableAccounts());
    }

    private void addPackageModelData(Model model) {
        model.addAttribute("packages", adminCatalogService.findAllPackages());
        addCategories(model);
        addConsultants(model);
    }
}
