package poly.asmjav203.controller;

import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.service.ConsultationCatalogService;

@Controller
public class ConsultationController {
    private final ConsultationCatalogService catalogService;

    public ConsultationController(ConsultationCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/consultation/list")
    public String list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) BigDecimal min,
            @RequestParam(required = false) BigDecimal max,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "default") String sort,
            Model model) {
        return showPackages(keyword, categoryId, min, max, page, sort, model);
    }

    @GetMapping("/consultation/search")
    public String search(
            @RequestParam Optional<String> keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "default") String sort,
            Model model) {
        return showPackages(keyword.orElse(""), null, null, null, page, sort, model);
    }

    @GetMapping("/consultation/category/{id}")
    public String byCategory(
            @PathVariable Integer id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "default") String sort,
            Model model) {
        return showPackages(null, id, null, null, page, sort, model);
    }

    @GetMapping("/consultation/search-price")
    public String byPrice(
            @RequestParam Optional<BigDecimal> min,
            @RequestParam Optional<BigDecimal> max,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "default") String sort,
            Model model) {
        return showPackages(null, null, min.orElse(null), max.orElse(null), page, sort, model);
    }

    @GetMapping("/consultation/detail/{id}")
    public String detail(@PathVariable Integer id, Model model) {
        ConsultationPackage consultationPackage = catalogService.findPackageById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("consultationPackage", consultationPackage);
        model.addAttribute("relatedPackages", catalogService.findRelatedPackages(consultationPackage, 3));
        return "consultation/detail";
    }

    private String showPackages(
            String keyword,
            Integer categoryId,
            BigDecimal min,
            BigDecimal max,
            int page,
            String sort,
            Model model) {
        Page<ConsultationPackage> packagePage = catalogService.searchPage(
                keyword, categoryId, min, max, page, ConsultationCatalogService.DEFAULT_PAGE_SIZE, sort);
        model.addAttribute("packagePage", packagePage);
        model.addAttribute("packages", packagePage.getContent());
        model.addAttribute("totalElements", packagePage.getTotalElements());
        model.addAttribute("categories", catalogService.findAllCategories());
        model.addAttribute("keyword", keyword == null ? "" : keyword);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("minPrice", min == null ? "" : min.toPlainString());
        model.addAttribute("maxPrice", max == null ? "" : max.toPlainString());
        model.addAttribute("sort", sort == null ? "default" : sort);
        return "consultation/list";
    }
}
