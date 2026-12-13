package poly.asmjav203.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import poly.asmjav203.config.SecurityConfig;
import poly.asmjav203.model.AdminReportOverview;
import poly.asmjav203.model.CategoryRevenueReport;
import poly.asmjav203.model.ReportStatusScope;
import poly.asmjav203.service.AdminReportService;

@WebMvcTest(AdminReportController.class)
@Import(SecurityConfig.class)
class AdminReportControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AdminReportService adminReportService;

    @Test
    @DisplayName("Anonymous truy cập /admin/reports bị chuyển hướng /login; STUDENT và CONSULTANT bị chặn 403")
    @Tag("smoke")
    void reports_nonAdminRoles_areBlocked() throws Exception {
        mockMvc.perform(get("/admin/reports"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/admin/reports").with(user("student@example.test").roles("STUDENT")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/reports").with(user("cv@example.test").roles("CONSULTANT")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN truy cập /admin/report được chuyển hướng sang /admin/reports")
    @Tag("regression")
    void legacyReportPath_redirectsToReports() throws Exception {
        mockMvc.perform(get("/admin/report").with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/admin/reports"));
    }

    @Test
    @DisplayName("ADMIN xem trang báo cáo thống kê với bộ lọc trạng thái và khoảng ngày")
    @Tag("smoke")
    void reports_adminRole_rendersDashboardView() throws Exception {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 31);
        AdminReportOverview overview = new AdminReportOverview(
                ReportStatusScope.CONFIRMED,
                from,
                to,
                new BigDecimal("900000"),
                2L,
                1,
                1,
                List.of(new CategoryRevenueReport(
                        1,
                        "career",
                        "Nghề nghiệp",
                        2L,
                        new BigDecimal("900000"),
                        new BigDecimal("500000"),
                        new BigDecimal("400000"),
                        new BigDecimal("450000"),
                        100)),
                List.of(),
                List.of());
        when(adminReportService.buildOverview(ReportStatusScope.CONFIRMED, from, to)).thenReturn(overview);

        mockMvc.perform(get("/admin/reports")
                        .param("status", "CONFIRMED")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reports/index"))
                .andExpect(model().attribute("report", overview))
                .andExpect(model().attributeExists("statusScopes"));
    }

    @Test
    @DisplayName("GET /admin/reports/export tải file CSV UTF-8 hợp lệ và trả 400 với section lạ")
    @Tag("smoke")
    void exportCsv_validReturnsAttachmentAndInvalidReturns400() throws Exception {
        byte[] sampleCsv = "\uFEFFCategory Code,Category Name\r\ncareer,Nghề nghiệp\r\n".getBytes(StandardCharsets.UTF_8);
        when(adminReportService.exportCsv("category", ReportStatusScope.ACTIVE, null, null)).thenReturn(sampleCsv);
        when(adminReportService.exportCsv("bad", ReportStatusScope.ACTIVE, null, null))
                .thenThrow(new IllegalArgumentException("Unsupported"));

        mockMvc.perform(get("/admin/reports/export")
                        .param("section", "category")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("careerpath-report-category.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().bytes(sampleCsv));

        mockMvc.perform(get("/admin/reports/export")
                        .param("section", "bad")
                        .with(user("admin@example.test").roles("ADMIN")))
                .andExpect(status().isBadRequest());
    }
}
