package poly.asmjav203.controller;

import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import poly.asmjav203.service.BookingService;
import poly.asmjav203.service.ConsultationCatalogService;
import poly.asmjav203.service.ConsultationCatalogService.HomeCatalogSummary;

@Controller
public class HomeController {
    private static final int POPULAR_PACKAGE_LIMIT = 3;

    private final ConsultationCatalogService catalogService;
    private final BookingService bookingService;

    public HomeController(ConsultationCatalogService catalogService, BookingService bookingService) {
        this.catalogService = catalogService;
        this.bookingService = bookingService;
    }

    @GetMapping({"/", "/home/index"})
    public String index(Model model) {
        HomeCatalogSummary summary = catalogService.loadHomeSummary(POPULAR_PACKAGE_LIMIT);
        model.addAttribute("featuredPackages", summary.featuredPackages());
        model.addAttribute("popularPackages", summary.popularPackages());
        model.addAttribute("consultants", catalogService.findAllConsultants());
        model.addAttribute("categories", catalogService.findAllCategories());
        model.addAttribute("packageCount", summary.packageCount());
        model.addAttribute("bookingCount", bookingService.countAll());
        return "home/index";
    }

    @GetMapping("/home/about")
    public String about() {
        return "home/about";
    }

    @GetMapping("/home/help")
    public String help() {
        return "home/help";
    }

    @GetMapping("/system/status")
    @ResponseBody
    public Map<String, String> status() {
        return Map.of("status", "UP", "application", "CareerPath Booking Portal");
    }
}
