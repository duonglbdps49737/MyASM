package poly.asmjav203.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import poly.asmjav203.model.AdminReportOverview;
import poly.asmjav203.model.ReportStatusScope;
import poly.asmjav203.service.AdminReportService;
import poly.asmjav203.support.Texts;

@Controller
public class AdminReportController {
    private static final MediaType TEXT_CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final AdminReportService adminReportService;

    public AdminReportController(AdminReportService adminReportService) {
        this.adminReportService = adminReportService;
    }

    @GetMapping("/admin/report")
    public String legacyRedirect() {
        return "redirect:/admin/reports";
    }

    @GetMapping("/admin/reports")
    public String index(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Model model) {
        ReportStatusScope scope = ReportStatusScope.parse(status);
        AdminReportOverview report = adminReportService.buildOverview(scope, from, to);
        model.addAttribute("report", report);
        model.addAttribute("statusScopes", ReportStatusScope.values());
        return "admin/reports/index";
    }

    @GetMapping("/admin/reports/export")
    public ResponseEntity<byte[]> exportCsv(
            @RequestParam String section,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        String safeSection = Texts.lower(section);
        byte[] csvBytes;
        try {
            csvBytes = adminReportService.exportCsv(safeSection, ReportStatusScope.parse(status), from, to);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported export section", exception);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_CSV_UTF8);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename("careerpath-report-" + safeSection + ".csv").build());
        return ResponseEntity.ok().headers(headers).body(csvBytes);
    }
}
